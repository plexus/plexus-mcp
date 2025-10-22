(ns net.arnebrasseur.my-mcp
  (:require
   [clojure.java.io :as io]
   [clojure.string :as str]
   [co.gaiwan.mcp :as mcp]
   [co.gaiwan.mcp.lib.nrepl-client :as nrepl]
   [co.gaiwan.mcp.state :as state]
   [net.arnebrasseur.fix-parens :as fix-parens]
   [lambdaisland.log4j2 :as log])
  (:import
   (clojure.lang LineNumberingPushbackReader)))

(defn find-root [{:keys [state session-id params] :as req}]
  (let [roots (get-in @state [:sessions session-id :roots])
        project-root (get-in params [:arguments :project_root])]
    (some #(when (and % (nrepl/nrepl-port %)) %)
          (cons project-root (keep :uri roots)))))

(defn repl-log-writer [root]
  (let [repl-log (if (.exists (io/file root "repl-sessions"))
                   (io/file root "repl-sessions/mcp_repl_log.clj")
                   (io/file root "repl_sessions/mcp_repl_log.clj"))]
    (.mkdirs (io/file (.getParent repl-log)))
    (io/writer repl-log :append true)))

(defn handle-eval [conn root code]
  (let [msgs @(nrepl/send-msg conn {:op "eval" :code code})]
    (with-open [w (repl-log-writer root)]
      (.write w (str ";;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;; " (java.time.Instant/now) "\n"))
      (.write w code)
      (.write w "\n")
      (doseq [{:keys [out err value] :as msg} msgs
              :when (or out err value)]
        (cond
          out (.write w (str (str/join "\n" (map #(str ";; " %) (str/split out #"\R"))) "\n"))
          err (.write w (str (str/join "\n" (map #(str ";; err>" %) (str/split err #"\R"))) "\n"))
          (contains? msg :value) (.write w (str ";;=> " value "\n\n")))))
    {:content (for [{:keys [out err value]} msgs
                    :when (or out err value)]
                (cond
                  out {:type "text" :text (str "stdout> " out)}
                  err {:type "text" :text (str "stderr> " err)}
                  value {:type "text" :text (str ";;=> " value)}))
     :isError (boolean (some #{"error"} (mapcat :status msgs)))}))

(defn error-response [message]
  {:content
   [{:type "text"
     :text message}]
   :isError false})

(defn ensure-conn [{:keys [root state session-id]}]
  (let [{:keys [nrepl-conn]} (get-in @state [:sessions session-id])]
    (or nrepl-conn
        (when-let [port (nrepl/nrepl-port root)]
          (let [conn (nrepl/new-session (nrepl/connect {:host "127.0.0.1" :port port}))]
            (swap! state assoc-in [:sessions session-id :nrepl-conn] conn)
            conn)))))

(state/add-tool
 {:name "clojure_eval"
  :title "Evaluate Clojure code using a connected REPL"
  :description "This MCP tool, named `clojure_eval`, evaluates Clojure code expressions. It's designed to execute and test Clojure code snippets within the current namespace.

## Key Features

The tool's single parameter, `code`, takes a string containing the Clojure expression(s) you want to evaluate.

* **Execution**: The tool evaluates the Clojure expression you provide. For instance, inputting "(+ 1 2)" will return `3`.
* **Multiple Expressions**: You can send multiple expressions in a single call. The tool will evaluate each one individually, and the results will be clearly separated in the output.
* **Code Reloading**: When using the require function to reload a namespace, always use the :reload option. For example: `(require '[your.namespace :reload])`. This ensures that you're using the most up-to-date version of the code.

## Example Uses

* Define a function, then test in on literal data

```
(defn my-function [s m]
  ,,,)

(my-function \"foo\" {:bar 123})
```

* Inspect system state

```
(:connections @your.namespace/state-atom)
```
"
  :schema (malli.json-schema/transform
           [:map
            [:code {:description "Clojure code to execute"} string?]
            [:project_root
             {:description "Path of the root of the project, to find the .nrepl-port file."} string?]])
  :tool-fn
  (fn tool-fn [{:keys [state session-id] :as req}
               {:keys [code project_root] :as args}]
    (log/debug :eval/called {:code code})
    (try
      (let [root (find-root req)
            conn (ensure-conn {:root root
                               :state state
                               :session-id session-id})]
        (if conn
          (let [res (handle-eval conn root (fix-parens/fix-parens code))]
            (log/debug :eval/res res)
            res)
          (error-response (str "Failed to find nREPL connection in any of the roots: "
                               {:mcp/roots (get-in @state [:sessions session-id :roots])
                                :project/root project_root}))))
      (catch Exception e
        (log/error :eval/failed {} :exception e))))})

#_
(state/add-tool
 {:name "clojure_find_vars"
  :title "Find matching public vars (functions or globals) in Clojure"
  :description "Given a partial function name, find all defined vars which
  contain that partial name as a substring of their fully qualified name

  Examples:
  * <input>fetch</input>
    <output>[\"#'clojure.tools.gitlibs.impl/git-fetch\"]</output>
  * <input>core/get-re</input>
    <output> [\"#'muuntaja.core/get-response-format-and-charset\", \"#'muuntaja.core/get-request-format-and-charset\"]</output>
"
  :schema (malli.json-schema/transform
           [:map
            [:partial-name {:description "Substring to look for in fully-qualified name"} string?]])
  :tool-fn
  (fn [{:keys [partial-name]}]
    {:content
     [{:type "text"
       :text (str
              (vec
               (for [ns (all-ns)
                     [_ var] (ns-publics ns)
                     :let [var-name (str var)]
                     :when (clojure.string/includes? var-name partial-name)]
                 var-name)))}]
     :isError false})})

(defn ns->path
  [ns-symbol]
  (-> (str ns-symbol)
      (str/replace #"\." "/")
      (str/replace #"-" "_")))

(defn find-var-start-end [var res]
  (let [rdr (LineNumberingPushbackReader. (io/reader res))]
    (loop [[f s] (read+string rdr false nil)]
      (when f
        (if (and (list? f) (= var (some #(when (symbol? %) %) (next f))))
          [(:line (meta f))
           (+ (:line (meta f)) (count (re-seq #"\R" s)))
           f
           s]
          (recur (read+string rdr false nil)))))))

(state/add-tool
 {:name "clojure_find_var"
  :title "Find the definition of a single var"
  :description "Given a namespace and var/function name, returns the full form.
  Can be used for def/defn/defmacro/deftest/defstyled, etc."
  :schema (malli.json-schema/transform
           [:map
            [:project_root {:description "Path of the root of the project, to find the .nrepl-port file."} string?]
            [:ns {:description "Namespace name, uses dots and dashes as separators, e.g. `com.acme.cool-widget`"} string?]
            [:var {:description "Var name, e.g. `juxt`, `get-cool-widgets`"} string?]])
  :tool-fn
  (fn [{:keys [state session-id] :as req} {:keys [project_root ns var]}]
    (try
      (let [root (find-root req)
            conn (ensure-conn {:root root
                               :state state
                               :session-id session-id})]
        (if-not conn
          (error-response (str "Failed to find nREPL connection in any of the roots: "
                               {:mcp/roots (get-in @state [:sessions session-id :roots])
                                :project/root project_root}))
          (let [path (ns->path ns)
                file (first (map
                             #(:resource-path (first @(nrepl/send-msg conn {:op "resource" :name (str path %)})))
                             [".clj" ".cljc" ".cljs"]))
                file (io/file file)
                [_ _ _ form-string] (find-var-start-end (symbol var) file)]
            {:content
             [{:type "text"
               :text (str "```\n" form-string "\n```")}]
             :isError false})))
      (catch Exception e
        (log/error :find-var/failed {} :exception e))))})

(state/add-tool
 {:name "clojure_replace_var"
  :title "Replace a single clojure top level def/defn/defmacro/... form"
  :description "Given a namespace and var/function name, and the new version as
  a complete form, update the file, then reload it. ALWAYS USE THIS TOOL TO EDIT
  CLOJURE FUNCTIONS. It makes sure the right file is updated in the right
  location, and it ensures that the form is well formed and does not contain
  syntax errors. It will attempt auto-correction of unbalanced parentheses, and
  it will take care of reloading the namespace after the change is made, so the
  REPL state stays up to date. If this causes a load error, the change will be
  rolled back. You will be informed if the operation succeeded or not, and if
  not, what the problem is, so you can attempt to fix it."
  :schema (malli.json-schema/transform
           [:map
            [:project_root {:description "Path of the root of the project, to find the .nrepl-port file."} string?]
            [:ns {:description "Namespace name, uses dots and dashes as separators, e.g. `com.acme.cool-widget`"} string?]
            [:var {:description "Var name, e.g. `juxt`, `get-cool-widgets`"} string?]
            [:form {:description "Full form, fully formatted. Can be any type of top-level named definition, e.g.
```
(defn get-cool-widgets
  \"Docs go here\"
  [arg & more]
  (call-other-fn arg))

(def ^:dynamic *thing* 123)

(deftest my-test
  (is (= 1 1)))

(o/defstyled my-component :div
  :blue
  ([arg]
   [:<> \"Hello\"]))
```
"} string?]])
  :tool-fn
  (fn [{:keys [state session-id] :as req} {:keys [project_root ns var form]}]
    (try
      (let [root (find-root req)
            conn (ensure-conn {:root root
                               :state state
                               :session-id session-id})
            form (fix-parens/fix-parens form)]
        (if-not conn
          (error-response (str "Failed to find nREPL connection in any of the roots: "
                               {:mcp/roots (get-in @state [:sessions session-id :roots])
                                :project/root project_root}))
          (let [path (ns->path ns)
                file (first (map
                             #(:resource-path (first @(nrepl/send-msg conn {:op "resource" :name (str path %)})))
                             [".clj" ".cljc" ".cljs"]))
                file (io/file file)
                orig (slurp file)
                [start end] (find-var-start-end (symbol var) file)
                lines (str/split (slurp file) #"\R")]
            (if-not (and start end)
              {:content
               [{:type "text"
                 :text (str "Function " var " not found in " ns)}]
               :isError true}
              (do
                (spit file
                      (str/join "\n"
                                (concat
                                 (take (dec start) lines)
                                 [form]
                                 (drop end lines))))
                (let [res @(nrepl/send-msg conn {:op "eval" :code (str "(require '" ns " :reload)")})]
                  (if-let [err (some :err res)]
                    (do
                      (spit file orig)
                      {:content
                       [{:type "text"
                         :text (str "Namespace failed to reload, change reverted. Error: " err)}]
                       :isError true})
                    {:content
                     [{:type "text"
                       :text (str "Updated " ns "/" var ":\n```\n" form "\n```")}]
                     :isError false})))))))
      (catch Exception e
        (log/error :replace-var/failed {} :exception e))))})

(state/add-tool
 {:name "clojure_add_var"
  :title "Add a single clojure top level def/defn/defmacro/... form to a namespace"
  :description "Given a namespace name, and a new top-level form add it to the
  end of the namespace, then reload it. It will attempt auto-correction of
  unbalanced parentheses, and it will take care of reloading the namespace after
  the change is made, so the REPL state stays up to date. If this causes a load
  error, the change will be rolled back. You will be informed if the operation
  succeeded or not, and if not, what the problem is, so you can attempt to fix
  it."
  :schema (malli.json-schema/transform
           [:map
            [:project_root {:description "Path of the root of the project, to find the .nrepl-port file."} string?]
            [:ns {:description "Namespace name, uses dots and dashes as separators, e.g. `com.acme.cool-widget`"} string?]
            [:form {:description "Full form, fully formatted. Can be any type of top-level named definition, e.g.
```
(defn get-cool-widgets
  \"Docs go here\"
  [arg & more]
  (call-other-fn arg))
```
"} string?]])
  :tool-fn
  (fn [{:keys [state session-id] :as req} {:keys [project_root ns var form]}]
    (try
      (let [root (find-root req)
            conn (ensure-conn {:root root
                               :state state
                               :session-id session-id})
            form (fix-parens/fix-parens form)]
        (if-not conn
          (error-response (str "Failed to find nREPL connection in any of the roots: "
                               {:mcp/roots (get-in @state [:sessions session-id :roots])
                                :project/root project_root}))
          (let [path (ns->path ns)
                file (first (map
                             #(:resource-path (first @(nrepl/send-msg conn {:op "resource" :name (str path %)})))
                             [".clj" ".cljc" ".cljs"]))
                file (io/file file)
                orig (slurp file)]
            (with-open [w (repl-log-writer root)]
              (.write w (str ";;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;; " (java.time.Instant/now) "\n"))
              (.write w (str ";; replacing " ns "/" var))
              (.write w (str "(in-ns '" ns ")\n"))
              (.write w (str form "\n\n")))

            (spit file
                  (str
                   (str/trim orig)
                   "\n\n"
                   (str/trim form)))
            (let [res @(nrepl/send-msg conn {:op "eval" :code (str "(require '" ns " :reload)")})]
              (if-let [err (some :err res)]
                (do
                  (spit file orig)
                  {:content
                   [{:type "text"
                     :text (str "Namespace failed to reload, change reverted. Error: " err)}]
                   :isError true})
                {:content
                 [{:type "text"
                   :text (str "Updated " ns "/" var ":\n```\n" form "\n```")}]
                 :isError false})))))
      (catch Exception e
        (log/error :replace-var/failed {} :exception e))))})

(defn start! []
  (mcp/run-http! {:port 4900}))

(comment


  (def conn (-> @state/state :sessions vals rand-nth :nrepl-conn))


  {:content
   [{:type "text"
     :text (str
            (vec
             (for [ns (all-ns)
                   [_ var] (ns-publics ns)
                   :let [var-name (str var)]
                   :when (clojure.string/includes? var-name partial-name)]
               var-name)))}]
   :isError false})

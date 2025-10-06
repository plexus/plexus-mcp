(ns net.arnebrasseur.my-mcp
  (:require
   [clojure.java.io :as io]
   [clojure.string :as str]
   [co.gaiwan.mcp.config :as config]
   [co.gaiwan.mcp.lib.nrepl-client :as nrepl]
   [co.gaiwan.mcp.state :as state]
   [lambdaisland.log4j2 :as log]))

(defn handle-eval [conn root code]
  (let [msgs @(nrepl/send-msg conn {:op "eval" :code code})
        repl-log (io/file root "repl_sessions/mcp_repl_log.clj")]
    (.mkdirs (io/file (.getParent repl-log)))
    (with-open [w (io/writer repl-log :append true)]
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

(state/add-tool
 {:name "clojure_eval"
  :title "Evaluate Clojure code using a connected REPL"
  :description "This MCP tool, named `clojure_eval`, evaluates Clojure code expressions. It's designed to execute and test Clojure code snippets within the current namespace.

;; ## Key Features

;; The tool's single parameter, `code`, takes a string containing the Clojure expression(s) you want to evaluate.

;; * **Execution**: The tool evaluates the Clojure expression you provide. For instance, inputting "(+ 1 2)" will return `3`.
;; * **Multiple Expressions**: You can send multiple expressions in a single call. The tool will evaluate each one individually, and the results will be clearly separated in the output.
;; * **Code Reloading**: When using the require function to reload a namespace, always use the :reload option. For example: `(require '[your.namespace :reload])`. This ensures that you're using the most up-to-date version of the code.

;; ## Example Uses

;; * Define a function, then test in on literal data

;; ```
;; (defn my-function [s m]
;;   ,,,)

;; (my-function \"foo\" {:bar 123})
;; ```

;; * Inspect system state

;; ```
;; (:connections @your.namespace/state-atom)
;; ```


;; "
  :schema (malli.json-schema/transform
           [:map
            [:code {:description "Clojure code to execute"} string?]
            [:project_root
             {:description "Path of the root of the project, to find the .nrepl-port file."} string?]])
  :tool-fn
  (fn tool-fn [{:keys [state session-id]} {:keys [code project_root]}]
    (log/debug :eval/called {:code code})
    (try
      (let [{:keys [nrepl-conn roots]} (get-in @state [:sessions session-id])
            res (cond
                  (not (or project_root roots))
                  (error-response "Client did not announce roots, can't find nrepl instance to connect to.")

                  (not nrepl-conn)
                  (if-let [[root port] (some #(when-let [port (nrepl/nrepl-port %)]
                                                [% port]) (cons project_root (keep :uri roots)))]
                    (let [conn (nrepl/new-session (nrepl/connect {:host "127.0.0.1" :port port}))]
                      (swap! state assoc-in [:sessions session-id :nrepl-conn] conn)
                      (handle-eval conn root code))
                    (error-response (str "No valid root in " (cons project_root roots))))

                  :else
                  (handle-eval nrepl-conn code))]
        (log/debug :eval/res res)
        res)
      (catch Exception e
        (log/error :eval/failed {} :exception e))))})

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

(defn start! []
  (config/start! [:system/http :system/watch-state]))

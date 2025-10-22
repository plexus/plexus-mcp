(ns net.arnebrasseur.fix-parens
  "Attempt to 'auto-heal' unmatched parentheses, since LLMs frequently mess these
  up."
  (:import
   (java.io PushbackReader StringReader StringWriter)))

(def open-pairs {\( \) \{ \} \[ \]})
(def close-pairs (into {} (map (juxt val key)) open-pairs))

(defn peek-col [rdr]
  (loop [col 0
         chars ()]
    (let [i (.read rdr)]
      (cond
        (= -1 i)
        col
        (= (long \space) i)
        (recur (inc col) (cons i chars))
        (= (long \newline) i)
        (recur 0 (cons i chars))
        :else
        (do
          (run! #(.unread rdr %) (cons i chars))
          col)))))

(defn fix-parens* [^PushbackReader rdr]
  (let [w (StringWriter.)]
    (loop [stack ()
           col 0]
      (let [i    (.read rdr)
            eof? (= -1 i)
            ch   (when-not eof? (char i))]
        (cond
          ;; end of input, add any missing closing delimiters
          eof?
          (doseq [[ch idx] stack]
            (.write w (long (get open-pairs ch))))

          ;; comment, copy till the next newline and reset column
          (= \; ch)
          (do
            (.write w i)
            (loop [i (.read rdr)]
              (let [eof? (= -1 i)]
                (when (not eof?)
                  (.write w i)
                  (when (not= (long \newline) i)
                    (recur (.read rdr))))))
            (recur stack 0))

          ;; escaped character literal, if this is the last character in the
          ;; input, add an extra backslash so it's not dangling, otherwise, just
          ;; copy the next character and continue. Good enough to also handle
          ;; stuff like \newline
          (= \\ ch)
          (do
            (.write w i)
            (let [i (.read rdr)
                  eof? (= -1 i)]
              (.write w (if eof? (long \\ ) i))
              (recur stack (inc col))))

          ;; Opening delimiter, push it to the stack together with the column it
          ;; occurs on
          (contains? open-pairs ch)
          (do
            (.write w i)
            (recur (cons [ch col] stack) (inc col)))

          ;; Closing delimiter. If it matches the most recent opening delimiter,
          ;; then include it in the output, otherwise skip it and move on.
          (contains? close-pairs ch)
          (let [[[open-delim _]] stack]
            (if (= open-delim (get close-pairs ch))
              (do
                (.write w i)
                (recur (next stack) (inc col)))
              (recur stack col)))

          ;; String mode, gets its own loop to deal with escaped quotes
          (= \" ch)
          (do
            (.write w i)
            (let [[stack col]
                  (loop [col (inc col)]
                    (let [i (.read rdr)
                          eof? (= -1 i)
                          col (inc col)
                          ch (when-not eof? (char i))]
                      ;; end of input? close the string. The outer loop will
                      ;; deal with the rest.
                      (.write w (if eof? (long \") i))
                      (cond
                        (or eof? (= \" ch))
                        [stack col]

                        (= \newline ch)
                        (recur 0)

                        ;; escape inside string, if its end of input, add extra
                        ;; backslash to 'close' the escape
                        (= \\ ch)
                        (let [i (.read rdr)
                              eof? (= -1 i)]
                          (.write w (if eof? (long \\ ) i)) ; write what comes next
                          (recur (inc col)))

                        :else
                        (recur col))))]
              (recur stack col)))

          ;; New line! Check what column the next input is on, any delimiters
          ;; that opened further to the right get closed before we write the
          ;; newline.
          (= \newline ch)
          (let [next-col (peek-col rdr)
                stack (loop [[[open-delim delim-col] :as stack] stack]
                        (if (and delim-col (< next-col delim-col))
                          (do
                            (.write w (long (get open-pairs open-delim)))
                            (recur (next stack)))
                          stack))]
            (.write w i) ; write the newline
            (recur stack 0)) ; reset column

          :else
          (do
            (.write w i)
            (recur stack (inc col))))))
    (.toString w)))

(defn fix-parens [s]
  (fix-parens* (PushbackReader. (StringReader. s) 120)))

(comment
  ;; some base cases, leave untouched
  (fix-parens "x")
  (fix-parens "(x)")

  ;; missing close, gets filled in
  (fix-parens "(x")

  ;; dangling close, gets removed
  (fix-parens "x)")

  ;; Missing closing `]`, we can tell because of the indentation
  (fix-parens
   "
(let [foo [{:bar 123}]
  (hello))")

  ;; delimiters inside strings are fine, including escaped quotes
  (fix-parens
   "
(let [foo \"b\\\"a([}r\"
  (hello))")

  ;; end of input after a backslash inside a string. Inserts an extra backslash to
  ;; 'complete' the escape sequence, then insert the closing quote to complete the
  ;; string.
  (fix-parens "[\"\\")

  (let [code (slurp (clojure.java.io/resource "net/arnebrasseur/fix_parens.clj"))]
    (= code (fix-parens code)))
  )

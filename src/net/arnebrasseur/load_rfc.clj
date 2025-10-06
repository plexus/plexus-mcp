(ns net.arnebrasseur.load-rfc
  (:require
   [co.gaiwan.mcp.config :as config]
   [co.gaiwan.mcp.lib.nrepl-client :as nrepl]
   [co.gaiwan.mcp.state :as state]
   [lambdaisland.log4j2 :as log]))


(state/add-tool
 {:name "load_rfc8"
  :title "Retrieve a specific RFC document"
  :description "Fetch and return the plain text version of a specific
  RFC (Request For Comments) as published by the IETF. Use this when asked to
  implement things based on a specific RFC.

  User: please add JWT support as per RFC 7519
  System: load_rfc(7519)
"
  :schema (malli.json-schema/transform
           [:map
            [:rfc_number {:description "The 4-digit number of the RFC document to load"} int?]])
  :tool-fn
  (fn load-rfc [_ {:keys [rfc_number]}]
    {:content
     [{:type "text"
       :text (slurp (str "https://www.rfc-editor.org/rfc/rfc" rfc_number ".txt"))}]})})

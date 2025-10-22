# HATO Reference

HTTP client for Clojure wrapping JDK 11+ HttpClient. Supports HTTP/1.1, HTTP/2, sync/async execution, and WebSockets.

## Core API (`hato.client`)

### HTTP Methods

```clojure
(require '[hato.client :as hc])

;; All methods accept URL + optional opts map
(hc/get url & [opts])
(hc/post url & [opts])
(hc/put url & [opts])
(hc/patch url & [opts])
(hc/delete url & [opts])
(hc/head url & [opts])
(hc/options url & [opts])

;; Core request function
(hc/request {:method :get :url "..." :opts...})
```

### Request Options

| Option | Type | Description |
|--------|------|-------------|
| `:url` | string | Absolute URL |
| `:method` | keyword | HTTP method (`:get`, `:post`, etc.) |
| `:headers` | map | Lowercase string keys → string/seq values |
| `:body` | string/bytes/stream/File | Request body |
| `:content-type` | keyword/string | Content-Type header |
| `:accept` | keyword/string | Accept header |
| `:query-params` | map | URL query parameters |
| `:form-params` | map | Form parameters (sets body) |
| `:multipart` | seq | Multipart form data (see below) |
| `:basic-auth` | map | `{:user "u" :pass "p"}` |
| `:oauth-token` | string | Bearer token |
| `:async?` | boolean | Async execution |
| `:http-client` | HttpClient/map | Client instance or config |
| `:timeout` | int | Request timeout (ms) |
| `:version` | keyword | `:http-1.1` / `:http-2` |
| `:as` | keyword | Response coercion (see below) |
| `:coerce` | keyword | `:unexceptional`/`:always`/`:exceptional` |
| `:throw-exceptions?` | boolean | Throw on HTTP errors |
| `:decompress-body?` | boolean | Auto-decompress response |

### Response Format

```clojure
{:uri "https://..."
 :status 200
 :body "..."  ; Coerced based on :as
 :headers {"content-type" "application/json" ...}
 :version :http-2
 :request-time 123  ; ms
 :http-client ...}
```

### Response Coercion (`:as`)

- `:string` - String (default)
- `:stream` - InputStream
- `:byte-array` - byte[]
- `:lines` - Stream<String> (lazy, must close)
- `:json` - Clojure data (requires cheshire)
- `:json-string-keys` - JSON with string keys
- `:clojure` - EDN
- `:transit+json` - Transit JSON (requires transit-clj)
- `:transit+msgpack` - Transit MessagePack
- `:auto` - Auto-detect from Content-Type

## Client Configuration

### Building HTTP Clients

```clojure
(hc/build-http-client {:connect-timeout 10000
                       :redirect-policy :always
                       :ssl-context ...
                       :cookie-policy :original-server
                       :version :http-2})
```

### Client Options

| Option | Type | Description |
|--------|------|-------------|
| `:connect-timeout` | int | Connection timeout (ms) |
| `:redirect-policy` | keyword | `:never`/`:normal`/`:always` |
| `:ssl-context` | SSLContext/map | SSL configuration |
| `:cookie-policy` | keyword | `:none`/`:all`/`:original-server` |
| `:proxy` | ProxySelector/`:no-proxy` | Proxy configuration |
| `:version` | keyword | `:http-1.1`/`:http-2` |
| `:authenticator` | Authenticator/map | Auth config |

## SSL/TLS Configuration

### SSL Context Creation

```clojure
(hc/->SSLContext {:keystore (io/resource "client.p12")
                  :keystore-pass "password"
                  :trust-store (io/resource "cacerts.p12")
                  :trust-store-pass "password"
                  :insecure? false})  ; Accept all certs
```

### Usage Examples

```clojure
;; Client cert auth
(hc/get "https://secure.com"
        {:http-client {:ssl-context {:keystore ... :keystore-pass ...}}})

;; Skip verification (testing)
(hc/get "https://insecure.com"
        {:http-client {:ssl-context {:insecure? true}}})
```

## Async Requests

```clojure
;; Future-based
@(hc/get "https://..." {:async? true})

;; Callback-based
(hc/get "https://..."
        {:async? true}
        (fn [resp] ...)  ; respond
        (fn [err] ...))  ; raise
```

## Query & Form Parameters

```clojure
;; Query params
(hc/get "https://..." {:query-params {:q "search" :tags ["a" "b"]}})

;; Form params (x-www-form-urlencoded)
(hc/post "https://..." {:form-params {:name "value"}})

;; JSON form params
(hc/post "https://..." {:form-params {:data {:nested "value"}}
                         :content-type :json})

;; Multi-param styles
{:multi-param-style :indexed}   ; a[0]=1&a[1]=2
{:multi-param-style :array}     ; a[]=1&a[]=2
;; Default: a=1&a=2
```

## Multipart Requests

```clojure
(hc/post "https://..."
         {:multipart [{:name "file" :content (io/file "data.txt")}
                      {:name "title" :content "My File"}
                      {:name "json" :content "{\"data\":1}" 
                       :content-type "application/json"}]})
```

### Multipart Part Options

- `:name` - Parameter name
- `:part-name` - Override name for ordering
- `:content` - String/File/InputStream/bytes
- `:file-name` - Filename for file parts
- `:content-type` - String or `{:mime-type "..." :charset "..."}`

## WebSockets (`hato.websocket`)

```clojure
(require '[hato.websocket :as ws])

;; Connect with event handlers
(let [conn @(ws/websocket "ws://echo.websocket.events"
                          {:on-message (fn [ws msg last?]
                                         (println "Received:" msg))
                           :on-close   (fn [ws status reason]
                                         (println "Closed:" status reason))
                           :on-error   (fn [ws err]
                                         (println "Error:" err))})]
  (ws/send! conn "Hello")
  (ws/ping! conn (ByteBuffer/wrap (.getBytes "ping")))
  (ws/close! conn))
```

### WebSocket Functions

- `(ws/websocket uri opts)` - Connect to WebSocket
- `(ws/send! ws data & [{:last? true}])` - Send message
- `(ws/ping! ws data)` - Send ping
- `(ws/pong! ws data)` - Send pong
- `(ws/close! ws & [status reason])` - Close connection
- `(ws/abort! ws)` - Abrupt close

### Event Handlers

- `:on-open` - Connection established
- `:on-message` - Message received
- `:on-ping` - Ping received
- `:on-pong` - Pong received
- `:on-close` - Connection closed
- `:on-error` - Error occurred

## Middleware System (`hato.middleware`)

### Default Middleware Stack

```clojure
[wrap-request-timing
 wrap-query-params
 wrap-basic-auth
 wrap-oauth
 wrap-user-info
 wrap-url
 wrap-decompression
 wrap-output-coercion
 wrap-exceptions
 wrap-accept
 wrap-accept-encoding
 wrap-multipart
 wrap-content-type
 wrap-form-params
 wrap-nested-params
 wrap-method]
```

### Custom Middleware

```clojure
(defn wrap-logging [client]
  (fn [req]
    (println "Request:" (:url req))
    (let [resp (client req)]
      (println "Response:" (:status resp))
      resp)))

(hc/request {:url "..." 
             :middleware [wrap-logging ...]})
```

## Content Conversion (`hato.conversion`)

### Automatic Decoding

```clojure
;; Auto-detect from Content-Type
(hc/get "..." {:as :auto})

;; Extensible via multimethod
(defmethod hato.conversion/decode :application/custom
  [resp _]
  (parse-custom-format (:body resp)))
```

## Error Handling

```clojure
;; Default: throws ex-info for non-2xx/3xx
(try
  (hc/get "https://.../404")
  (catch ExceptionInfo e
    (let [resp (ex-data e)]
      (:status resp))))  ; => 404

;; Return response without throwing
(hc/get "https://.../404" {:throw-exceptions? false})
```

## Advanced Configuration

### System Properties

```bash
# Debug logging
-Djdk.httpclient.HttpClient.log=all

# Connection pool
-Djdk.httpclient.keepalivetimeout=1200
-Djdk.httpclient.connectionPoolSize=0

# Redirect limits
-Djdk.httpclient.redirects.retrylimit=10

# SSL defaults (alternative to programmatic config)
-Djavax.net.ssl.keyStore=path.p12
-Djavax.net.ssl.keyStorePassword=pass
-Djavax.net.ssl.trustStore=cacerts.p12
```

### Optional Dependencies

- **JSON**: `[cheshire "5.11.0"]`
- **Transit**: `[com.cognitect/transit-clj "1.0.329"]`

## Performance Notes

- HTTP/2 by default with fallback to HTTP/1.1
- Connection pooling enabled by default
- Persistent connections reused automatically
- Gzip/deflate compression supported
- Async execution for non-blocking I/O
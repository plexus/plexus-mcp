## Component with tag+id, and a render function which returns a string.

HTML:
<small id="email-help" class="form-help-text">Enter the email associated with your account.</small>

CSS:
.form-help-text
{display: block;
 margin-top: var(--spacing-xs);
 font-size: 0.875rem;
 color: #6c757d;}

CLOJURE:
(o/defstyled email-help :small#email-help
  {margin-top: "var(--spacing-xs)"
   font-size: "0.875rem"
   color: "#6c757d"}
  ([]
   "Enter the email associated with your account."))

----
## Component without render body

HTML:
<button type=submit>Login</button>

CSS:
button {
    width: 100%;
    padding: var(--spacing-sm);
    border: none;
    border-radius: 4px;
    background-color: var(--primary-color);
    color: white;
    font-size: 1rem;
    font-weight: bold;
    cursor: pointer;
    transition: background-color 0.2s ease-in-out;
}

CLOJURE:
;; component definition
(o/defstyled button :button
   {:width "100%"
    :padding "var(--spacing-sm)"
    :border "none"
    :border-radius "4px"
    :background-color "var(--primary-color)"
    :color "white"
    :font-size "1rem"
    :font-weight "bold"
    :cursor "pointer"
    :transition "background-color 0.2s ease-in-out"})
    
;; usage
[button {:type "submit"} "Login"]

----

## Component with Tailwind-style classes, a nested separately styled ".content" direct descendant, and a render function which returns a fragment

HTML
<div class="page-grid">
  {{sidebar}}
  <div class="content">
    {{content}}
  </div>
</div>

CSS:
.page-grid {
  position: relative;
  height: 100%;
}

@media (min-width: 768px) {
  .page-grid {
    display: flex;
  }
}
.content {
  flex: 1 1 0%;
  padding: 0.5rem; 
  background-color: #f3f4f6; 
}

@media (min-width: 768px) {
  .content {
    padding: 2.5rem;
  }
}

CLOJURE:
(o/defstyled page-grid :div
  :relative :h-full :md:flex
  [:>.content :flex-1 :p-2 :md:p-10 :bg-gray-100]
  ([sidebar content]
   [:<>
    sidebar
    [:div.content
     content]]))

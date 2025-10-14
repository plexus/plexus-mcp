Analyze this project, and create a file OVERVIEW.md, containing a numbered list
of discrete things this library can do. It should be like the table of contents
of a recipe book, focus on tasks and use cases that people might want to
achieve. Omit empty claims like "good performance", but focus on things a
programmer might want to achieve with this library.

Try to be exhaustive. Describe each in under 50 words. Stop when you feel you've
properly covered all capabilities. Consider both README, implementation files,
and tests.

----

Now, for each of these, create a file features/nnn_desc.md, e.g.
features/011_pluggable_coercion.md. It should contain a heading, description of
the feature, overview of the main API namespaces and functions with full
signature, docstring, optional keyword args, etc. Highlight any specific caveats
or things to watch out for. Finally finish with a few examples. Aim for ~1000
words for each feature.

Be sufficiently exhaustive in your description, it should give a good overview
of the feature, the why, what, how, when to use it, etc.

For the API, focus on public namespaces and functions. Don't mention internal
implementation details. Make it look like well written API reference
documentation, including function signature, docstring, argument and return
types. Document protocols and multimethods if it looks like they are meant to be
extended by users. Document the shape of data, like which keys are expected in a
map argument (optional or required).

In examples and API overviews, be careful of correct Clojure/LISP syntax,
including surrounding parentheses. Make examples simple, self-contained,
demonstrating the feature, task or use case precisely and clearly.

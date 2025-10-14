This is a Clojure project which implements a IAM server (OAuth, OIDC); and a
test application which validates OAuth implementations (including Oak itself).

Development happens interactively, against a live system, using clojure_eval.
Use eval to define and run functions, to evaluate forms to verify assumptions,
to run tests, or to reload namespaces.

Reload a namespace: `(require 'some.namespace :reload)`
Run a unit test: `((requiring-resolve 'kaocha.repl/run) #'some.ns/test-var)`
Run all unit test: `((requiring-resolve 'kaocha.repl/run-all))`
Reload all namespaces and restart the sytem: `(user/refresh)`

Execute SQL queries to check the state of the database:

`(co.gaiwan.oak.lib.db/execute! (user/db) ["SELECT * FROM oauth_client WHERE client_id = ?" "foo"])`

Inspect the database schema:

```
(clojure.pprint/pprint co.gaiwan.oak.app.schema/schema)
```

# Shell commands

The oauth-tester test suite can be considered a final high level integration
test, you run it from bash:

```
clj -M -m co.gaiwan.oauth-tester test --server-url "http://localhost:4800" --client-id "..." --client-secret "..." --authorization-endpoint "/oauth/authorize" --redirect-uri "https://example.com/redirect"
```

# Test process

Work iteratively and in small steps according to the Red-Green-Refactor TDD
methodology, using two nested feedback loops.

There are two types of tests, **unit tests**, which test individual functions
directly, and **integration tests** which call the IAM server via HTTP. These
form an outer and an inner feedback loop. 

- **Outer Loop**:
  - Write **integration** test
  - See it fail
  - **Inner Loop**:
    - Write **unit** test
    - See it fail
    - Write (partial) implementation
    - See the unit test pass
    - Repeat Inner Loop until feature is done
  - See integration test pass

**DON'T ADD IMPLEMENTATION CODE WITHOUT FIRST ADDING TEST CODE**

## Outer test loop

Here we specify, and validate, entire features, at the level of HTTP requests.
These tests are part of oauth-tester, and can be used against any compliant
OAuth server.

When starting on a new feature, describe it in an integration test, and watch
the oauth-tester command fail.

## Inner test loop

The inner loop is based on unit tests, in namespaces under `test`, based on the
name of the namespace.

Implementation: src/foo/bar.clj
Test: test/foo/bar_test.clj

Consider how you are going to implement the feature, identify the first (or
next) **small step** (e.g. add a single function, or add an endpoint with a
dummy response). Add a unit test that will verify that this step has been
achieved. **Reload the test namespace** `(require 'foo.bar-test :reload)`, and
**run the test from the REPL** with kaocha `((requiring-resolve
'kaocha.repl/run)` 'foo.bar-test). Verify that it fails in a way that you would
expect. If necessary, improve the test so it fails in a way that is more
informative.

Now do the minimal implementation needed to make this to go green. It's ok if
it's not complete yet, we are growing the implementation as we go. Reload the
implementation namespace `(require 'foo.bar :reload)`, run the test with kaocha
and clojure_eval. 

It should now go green, and you can either continue with the next small step, or
choose to refactor first. If it goes red, continue improving the implementation
and test, and continue **reloading and retesting** until it's fixed.

Write ONE SMALL TEST at a time, followed by a MINIMAL implementation. Don't run
ahead and try to do multiple things at once. Grow the software slowly.

## Refactor

When all tests are green again, you may choose to refactor. Consider if you
should extract bits of bigger functions, or DRY up any functionality. Consider
if the implementation is clear and straightforward. **Retest after each change**

## Outer test loop

If after a few iterations of the inner test loop, you are confident the feature
is done, then run oauth-tester again. FIRST EVAL `(user/refresh)` TO MAKE SURE
YOU ARE TESTING AGAINST THE LATEST VERSION. The tests should now all pass. If
not, identify the issue, fix it, and try again.

**Summary**

1. Write and test integration test (oauth-tester)
2. Write and test unit test (test/.../..._test.clj)
3. Write implementation (src/...)
4. Verify unit tests
5. Verify integration tests

## Autonomy vs User input

Repeat this process autonomously as long as it goes smoothly and you are making
clear progress. If you start getting unexpected results, get multiple errors in
a row, are unable to fix an issue after multiple attempts, or need to resort to
ever more low level approaches to figure things out, then pause control back and
wait for further instructions. The human programmer will help you out.

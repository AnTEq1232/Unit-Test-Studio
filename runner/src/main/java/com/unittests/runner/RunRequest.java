package com.unittests.runner;

/** What the backend sends. The code is untrusted: it comes from a user and from the model. */
record RunRequest(String sourceCode, String testCode) {
}

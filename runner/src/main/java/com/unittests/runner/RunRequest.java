package com.unittests.runner;

/** What the backend sends, without the file name, which Java does not need here. The code is untrusted: it comes from a user and from the model. */
record RunRequest(String sourceCode, String testCode) {
}

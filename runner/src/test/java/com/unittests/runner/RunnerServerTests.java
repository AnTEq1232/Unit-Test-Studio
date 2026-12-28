package com.unittests.runner;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RunnerServerTests {

	@TempDir
	private Path folder;

	@Test
	void answersThroughTheSocketAlsoAfterAnUnreadableRequest() throws Exception {
		Path socket = Files.createFile(folder.resolve("runner.sock"));
		Thread.ofVirtual().start(() -> {
			try {
				new RunnerServer(socket).serve();
			}
			catch (IOException ex) {
				// The test below fails without an answer
			}
		});

		assertThat(ask(socket, "not json")).isEmpty();
		assertThat(ask(socket, "{\"sourceName\": \"A.java\", \"sourceCode\": \"class A {\", \"testCode\": \"\"}")).contains("CODE_DOES_NOT_COMPILE",
				"line 1", "\"tests\":[]");
	}

	private static String ask(Path socket, String request) throws Exception {
		try (SocketChannel channel = connect(socket)) {
			Channels.newOutputStream(channel).write(request.getBytes(StandardCharsets.UTF_8));
			channel.shutdownOutput();
			return new String(Channels.newInputStream(channel).readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static SocketChannel connect(Path socket) throws Exception {
		for (int attempt = 0;; attempt++) {
			try {
				return SocketChannel.open(UnixDomainSocketAddress.of(socket));
			}
			catch (IOException ex) {
				if (attempt == 50) {
					throw ex;
				}
				Thread.sleep(100);
			}
		}
	}

}

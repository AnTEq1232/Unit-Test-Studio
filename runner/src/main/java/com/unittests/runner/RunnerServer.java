package com.unittests.runner;

import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;

import tools.jackson.databind.json.JsonMapper;

/**
 * Answers the backend through a socket file, because the container has no network. Each connection
 * carries one JSON request and one JSON answer. Runs are done one after another.
 */
public final class RunnerServer {

	private static final int MAX_REQUEST_BYTES = 1_000_000;

	private static final Duration LIMIT = Duration.ofSeconds(20);

	private final JsonMapper json = JsonMapper.builder().build();

	private final JavaTestRunner runner = new JavaTestRunner(LIMIT);

	private final Path socket;

	RunnerServer(Path socket) {
		this.socket = socket;
	}

	public static void main(String[] args) throws IOException {
		new RunnerServer(Path.of(args[0])).serve();
	}

	void serve() throws IOException {
		// Left behind when the container was stopped
		Files.deleteIfExists(socket);
		try (ServerSocketChannel server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)) {
			server.bind(UnixDomainSocketAddress.of(socket));
			// The backend is a different user in a different container
			Files.setPosixFilePermissions(socket, PosixFilePermissions.fromString("rw-rw-rw-"));
			// The tests run as the same user and could delete the socket. Docker then starts the server again.
			while (Files.exists(socket)) {
				answer(server);
			}
		}
		throw new IOException("The socket has disappeared");
	}

	private void answer(ServerSocketChannel server) throws IOException {
		try (SocketChannel client = server.accept()) {
			byte[] request = Channels.newInputStream(client).readNBytes(MAX_REQUEST_BYTES);
			RunResult result = runner.run(json.readValue(request, RunRequest.class));
			Channels.newOutputStream(client).write(json.writeValueAsBytes(result));
		}
		catch (InterruptedException ex) {
			throw new IOException(ex);
		}
		catch (Exception ex) {
			// The backend gets no answer and reports it. The message could repeat the code, so it is not logged.
			System.err.println("A run failed with " + ex.getClass().getSimpleName());
		}
	}

}

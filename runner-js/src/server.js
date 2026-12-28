import { chmod, rm } from "node:fs/promises";
import { existsSync } from "node:fs";
import { createServer } from "node:net";
import { pathToFileURL } from "node:url";
import { runTests } from "./runner.js";

const MAX_REQUEST_BYTES = 1_000_000;

/**
 * Answers the backend through a socket file, because the container has no network. Each connection
 * carries one JSON request and one JSON answer. Runs are done one after another.
 */
export async function serve(socket, { onSocketLost = () => {} } = {}) {
  let previous = Promise.resolve();
  // The backend closes its side after the request and then waits for the answer
  const server = createServer({ allowHalfOpen: true }, (client) => {
    client.on("error", () => client.destroy());
    const request = read(client);
    previous = previous.then(async () => {
      try {
        client.end(JSON.stringify(await runTests(JSON.parse(await request))));
      } catch (error) {
        // The backend gets no answer and reports it. The message could repeat the code, so it is not logged.
        console.error(`A run failed with ${error?.name}`);
        client.destroy();
      }
      // The tests run as the same user and could delete the socket
      if (!existsSync(socket)) onSocketLost();
    });
  });
  // Left behind when the container was stopped
  await rm(socket, { force: true });
  await new Promise((resolve, reject) => server.once("error", reject).listen(socket, resolve));
  // The backend is a different user in a different container
  await chmod(socket, 0o666);
  return server;
}

function read(client) {
  const request = new Promise((resolve, reject) => {
    const chunks = [];
    let size = 0;
    client.on("data", (chunk) => {
      size += chunk.length;
      if (size > MAX_REQUEST_BYTES) {
        client.destroy();
        return;
      }
      chunks.push(chunk);
    });
    client.on("end", () => resolve(Buffer.concat(chunks).toString("utf8")));
    client.on("close", () => reject(new Error("The connection was closed too early")));
  });
  // Awaited later, when it is this request's turn
  request.catch(() => {});
  return request;
}

if (import.meta.url === pathToFileURL(process.argv[1]).href) {
  // The first process in a container ignores signals that it does not handle
  process.on("SIGTERM", () => process.exit(143));
  // Docker then starts the server again
  await serve(process.argv[2], { onSocketLost: () => process.exit(1) });
}

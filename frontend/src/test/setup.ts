import { cleanup } from "@testing-library/react";
import { afterEach, vi } from "vitest";

// The real editor needs a browser that measures text, so the tests use a plain text field
vi.mock("../components/CodeEditor", () => import("./FakeCodeEditor"));

// jsdom has no modal dialogs
HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) {
  this.open = true;
};
HTMLDialogElement.prototype.close ??= function (this: HTMLDialogElement) {
  this.open = false;
  this.dispatchEvent(new Event("close"));
};

afterEach(() => {
  cleanup();
  localStorage.clear();
});

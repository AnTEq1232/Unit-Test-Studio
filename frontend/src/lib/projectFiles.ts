import type { CodeFile, Framework } from "../api/types";

/** The backend has the same limits. */
export const MAX_FILES = 10;
const MAX_ALL_CHARACTERS = 60_000;

/** A file that may be used by the tested one. The folder of a dropped file is unknown, so it has only a name. */
export interface ProjectFile extends CodeFile {
  folderUnknown?: boolean;
}

interface Need {
  /** The name shown to the user. */
  label: string;
  /** Where the file may be, relative to the folder of the tested file. Scripts may have no extension. */
  paths: string[];
  /** The path starts in the main folder of the project (@/), and its place is only a guess. */
  alias?: string;
  /** False for a Java name that may also come from a library. */
  certain: boolean;
}

export interface LinkedFiles {
  /** Named by their paths relative to the folder of the tested file. */
  used: CodeFile[];
  /** The given files that are used. */
  origins: ProjectFile[];
  /** Names of the files that the code certainly needs. */
  missing: string[];
  /** Paths where the missing files may be. */
  wanted: string[];
}

/** Finds the files that the main one uses, directly or through other files. */
export function linkFiles(main: CodeFile, files: ProjectFile[], framework: Framework, aliasRoot = ""): LinkedFiles {
  const candidates = files.filter((file) => isJava(file.name) === (framework === "JAVA_JUNIT5"));
  const found = new Map<ProjectFile, CodeFile>();
  const open = new Map<string, Need>();
  const queue = [main];
  const use = (match: Match) => {
    if (found.has(match.origin)) return;
    found.set(match.origin, match.file);
    queue.push(match.file);
  };
  while (queue.length > 0) {
    const file = queue.shift()!;
    const needs = framework === "JAVA_JUNIT5" ? javaNeeds(file.code, main.code) : scriptNeeds(file, aliasRoot);
    for (const need of needs) {
      if (need.paths.some((path) => key(path) === key(main.name))) continue;
      const match = findFile(need, candidates, found);
      if (match) use(match);
      else open.set(key(need.paths[0]), need);
    }
    if (queue.length > 0 || open.size !== 1) continue;
    // The name of an index file does not say which import it is for, so only one may be left
    const [[id, need]] = open;
    const index = candidates.find((file) => file.folderUnknown && !found.has(file) && isIndex(file.name));
    if (index && framework === "TS_VITEST") {
      open.delete(id);
      use({ origin: index, file: { name: `${withoutExtension(need.paths[0])}/${index.name}`, code: index.code } });
    }
  }
  const needs = [...open.values()];
  return {
    used: [...found.values()],
    origins: [...found.keys()],
    missing: [...new Set(needs.filter((need) => need.certain).map((need) => need.label))],
    wanted: [...new Set(needs.flatMap((need) => need.paths))],
  };
}

/** A dropped index file waits until it is clear which folder it belongs to. */
export function isIndex(name: string): boolean {
  return /^index\.\w+$/.test(name);
}

/** Returns a message for the user, or an empty text when the files can be sent. */
export function limitProblem(main: string, others: CodeFile[]): string {
  if (others.length > MAX_FILES) return "The code uses too many files. The limit is 10. Remove some of them.";
  const long = others.find((file) => file.code.length > 15_000);
  if (long) return `${long.name} is too long. The limit is 15,000 characters.`;
  const total = others.reduce((sum, file) => sum + file.code.length, main.length);
  return total > MAX_ALL_CHARACTERS ? "The files are too long. The limit for all of them is 60,000 characters." : "";
}

/** The dropped file to test: the one that uses the most of the others. */
export function chooseMain(files: CodeFile[]): CodeFile {
  const tested = files.filter((file) => !/\.(test|spec)\.\w+$|Tests?\.java$/.test(file.name));
  const uses = (file: CodeFile) =>
    linkFiles(file, asDropped(files.filter((other) => other !== file)), isJava(file.name) ? "JAVA_JUNIT5" : "TS_VITEST").used
      .length;
  return (tested.length > 0 ? tested : files)
    .map((file) => ({ file, count: uses(file) }))
    .reduce((best, next) => (next.count > best.count ? next : best)).file;
}

export function asDropped(files: CodeFile[]): ProjectFile[] {
  return files.map((file) => ({ ...file, folderUnknown: true }));
}

/** Where @/ most likely leads in a repository: the closest src folder, or the main one. */
export function aliasRootFor(url: string | null): string {
  if (!url) return "";
  const parts = new URL(url).pathname.split("/").slice(3, -1);
  if (parts[0] === "blob") parts.shift();
  // Everything after the branch
  const folders = parts.slice(parts[0] === "refs" ? 3 : 1);
  return "../".repeat(folders.length - 1 - folders.lastIndexOf("src"));
}

interface Match {
  origin: ProjectFile;
  file: CodeFile;
}

function findFile(need: Need, files: ProjectFile[], found: Map<ProjectFile, CodeFile>): Match | null {
  const current = (file: ProjectFile) => found.get(file)?.name ?? file.name;
  const known = files.find(
    (file) =>
      (!file.folderUnknown || found.has(file)) &&
      need.paths.some((path) => key(path) === key(current(file)) || (need.alias && endsWith(current(file), need.alias))),
  );
  if (known) return { origin: known, file: found.get(known) ?? { name: known.name, code: known.code } };

  const free = files.filter((file) => file.folderUnknown && !found.has(file));
  for (const path of need.paths) {
    const base = baseName(key(path));
    const origin = free.find((file) => baseName(withoutExtension(file.name)) === base);
    if (origin) return { origin, file: { name: withoutExtension(path) + extension(origin.name), code: origin.code } };
  }
  return null;
}

const ASSET = /\.(css|scss|sass|less|svg|png|jpe?g|gif|webp|avif|ico|woff2?|ttf|mp[34]|json)$/i;

function scriptNeeds({ name, code }: CodeFile, aliasRoot: string): Need[] {
  const text = withoutComments(code);
  const imports = [
    ...[...text.matchAll(/(?:^|[;\n])\s*(?:import|export)\s+(?:([^"'`;]*?)\bfrom\s*)?["']([^"'\n]+)["']/g)]
      .filter(([, names]) => !onlyTypes(names ?? ""))
      .map((match) => match[2]),
    ...[...text.matchAll(/\b(?:import|require)\s*\(\s*["']([^"'\n]+)["']\s*\)/g)].map((match) => match[1]),
  ];
  return [...new Set(imports.map((path) => path.replace(/[?#].*$/, "")))]
    .filter((path) => /^(\.\.?(\/|$)|[@~]\/)/.test(path) && !ASSET.test(path))
    .map((path) => {
      const label = withoutExtension(path).split("/").findLast((part) => !/^(\.\.?|index|)$/.test(part)) ?? "index";
      if (/^[@~]/.test(path)) {
        const alias = normalize(path.slice(2));
        return { label, paths: [normalize(aliasRoot + alias)], alias, certain: true };
      }
      return { label, paths: [normalize(`${name.slice(0, name.lastIndexOf("/") + 1)}${path}`)], certain: true };
    });
}

/** Such imports disappear when the code runs. */
function onlyTypes(names: string): boolean {
  if (/^type\s+[\w${*]/.test(names)) return true;
  const list = /^\{([^}]*)\}\s*$/.exec(names)?.[1].split(",").filter((item) => item.trim());
  return !!list?.length && list.every((item) => /^\s*type\s+\w/.test(item));
}

/** Classes that Java finds without an import, apart from the ones in the same package. */
const JAVA_LANG = new Set(
  `Appendable AutoCloseable CharSequence Cloneable Comparable Iterable ProcessHandle Readable Runnable StringTemplate
  Boolean Byte Character Class ClassLoader ClassValue Double Enum Float InheritableThreadLocal Integer Long Math Module
  ModuleLayer Number Object Package Process ProcessBuilder Record Runtime RuntimePermission ScopedValue Short StackTraceElement
  StackWalker StrictMath String StringBuffer StringBuilder System Thread ThreadGroup ThreadLocal Throwable Void
  Override Deprecated FunctionalInterface SafeVarargs SuppressWarnings`.split(/\s+/),
);
const JAVA_LANG_FAILURE =
  /^(Arithmetic|ArrayIndexOutOfBounds|ArrayStore|ClassCast|ClassNotFound|CloneNotSupported|EnumConstantNotPresent|IllegalAccess|IllegalArgument|IllegalCaller|IllegalMonitorState|IllegalState|IllegalThreadState|IndexOutOfBounds|Instantiation|Interrupted|LayerInstantiation|Match|NegativeArraySize|NoSuchField|NoSuchMethod|NullPointer|NumberFormat|ReflectiveOperation|Runtime|Security|StringIndexOutOfBounds|TypeNotPresent|UnsupportedOperation|WrongThread|)Exception$|^(Abstract\w+|Assertion|BootstrapMethod|ClassCircularity|ClassFormat|ExceptionInInitializer|IllegalAccess|IncompatibleClassChange|Instantiation|Internal|Linkage|NoClassDefFound|NoSuchField|NoSuchMethod|OutOfMemory|StackOverflow|Unknown|UnsatisfiedLink|UnsupportedClassVersion|Verify|VirtualMachine|)Error$/;

function javaNeeds(code: string, mainCode: string): Need[] {
  const text = withoutComments(code).replace(/"""[\s\S]*?"""|"(?:\\.|[^"\\\n])*"/g, '""');
  const home = packageOf(withoutComments(mainCode));
  const own = packageOf(text);
  const path = (parts: string[], name: string) => {
    const different = home.findIndex((part, i) => part !== parts[i]);
    const shared = different === -1 ? home.length : different;
    return [...home.slice(shared).map(() => ".."), ...parts.slice(shared), `${name}.java`].join("/");
  };

  // Usually the first two parts, such as com.shop. Projects of Spring share theirs with the library.
  const prefix = home.slice(0, home[1] === "springframework" ? 4 : 2);

  const needs: Need[] = [];
  const imported = new Set<string>();
  const packages = [own];
  let certain = true;
  for (const [, isStatic, name] of text.matchAll(/^\s*import\s+(static\s+)?([\w.]+(?:\.\*)?)\s*;/gm)) {
    const parts = name.split(".");
    const type = parts.findIndex((part) => /^[A-Z]/.test(part));
    const ofProject = home.length > 0 && prefix.every((part, i) => part === parts[i]);
    if (type === -1) {
      if (ofProject) packages.push(parts.slice(0, -1));
      else if (!isStatic) certain = false;
      continue;
    }
    if (!isStatic) imported.add(parts.at(-1)!);
    if (ofProject) needs.push({ label: parts[type], paths: [path(parts.slice(0, type), parts[type])], certain: true });
  }

  const body = text.replace(/^\s*(import|package)\s[^;]*;/gm, "");
  const declared = new Set([
    ...[...body.matchAll(/\b(?:class|interface|enum|record)\s+(\w+)/g)].map((match) => match[1]),
    // Type parameters, such as Item in <Item extends Product>
    ...[...body.matchAll(/(?:\b(?:class|interface|record)\s+\w+\s*|\b(?:public|private|protected|static|final|abstract|default)\s+|[;{}]\s*)<([^(){};]*?)>+\s*[\w({]/g)].flatMap(
      (match) => match[1].split(",").map((item) => item.trim().split(/\s/)[0]),
    ),
  ]);
  const names = new Set([...body.matchAll(/(?<![\w.$])[A-Z][\w$]*/g)].map((match) => match[0]));
  for (const name of names) {
    // Names in capital letters are constants or type parameters
    const isType = !/^[A-Z][A-Z0-9_]*$/.test(name);
    const isKnown = imported.has(name) || declared.has(name) || JAVA_LANG.has(name) || JAVA_LANG_FAILURE.test(name);
    if (isType && !isKnown) needs.push({ label: name, paths: packages.map((parts) => path(parts, name)), certain });
  }
  return needs;
}

function packageOf(code: string): string[] {
  return /^\s*package\s+([\w.]+)\s*;/m.exec(code)?.[1].split(".") ?? [];
}

/** Knows about texts, so an address in quotes does not start a comment. */
function withoutComments(code: string): string {
  const texts = /"""[\s\S]*?"""|"(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])*'|\/\/.*|\/\*[\s\S]*?\*\//g;
  return code.replace(texts, (part) => (part.startsWith("/") ? " " : part));
}

/** Removes "." and "..", except at the beginning. */
function normalize(path: string): string {
  const parts: string[] = [];
  for (const part of path.split("/")) {
    if (part === "..") {
      if (parts.length > 0 && parts.at(-1) !== "..") parts.pop();
      else parts.push(part);
    } else if (part !== "" && part !== ".") {
      parts.push(part);
    }
  }
  // An import of a folder means its index file
  return parts.length === 0 || parts.at(-1) === ".." ? [...parts, "index"].join("/") : parts.join("/");
}

function isJava(name: string): boolean {
  return /\.java$/i.test(name);
}

function withoutExtension(path: string): string {
  return path.replace(/\.(java|tsx?|jsx?)$/i, "");
}

function extension(path: string): string {
  return path.slice(withoutExtension(path).length);
}

function baseName(path: string): string {
  return path.slice(path.lastIndexOf("/") + 1);
}

/** The same for "ui", "ui/index" and "ui/index.ts", which mean the same in an import. */
function key(path: string): string {
  return withoutExtension(path).replace(/\/index$/, "");
}

function endsWith(path: string, end: string): boolean {
  return `/${key(path)}`.endsWith(`/${key(end)}`);
}

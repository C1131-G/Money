import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import { dirname, resolve } from "node:path";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "../apps/android");
const wrapper = process.platform === "win32" ? "gradlew.bat" : "./gradlew";
const args = process.argv.slice(2);

if (args.length === 0) {
  console.error("Pass a Gradle task, for example assembleDebug.");
  process.exit(2);
}

const result = spawnSync(wrapper, args, {
  cwd: root,
  stdio: "inherit",
  shell: process.platform === "win32",
});

if (result.error) {
  console.error(result.error.message);
  process.exit(1);
}
process.exit(result.status ?? 1);

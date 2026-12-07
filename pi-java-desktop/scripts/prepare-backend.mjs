import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));
const repo = path.resolve(here, "../..");
const pom = fs.readFileSync(path.join(repo, "pom.xml"), "utf8");
const version = pom.match(/<version>([^<]+)<\/version>/)?.[1];
if (!version) throw new Error("cannot read project version from pom.xml");

const platform = process.platform === "win32"
    ? "windows"
    : process.platform === "darwin" ? "macos" : "linux";
const arch = process.arch === "arm64" ? "aarch64" : process.arch;
const distDir = path.join(repo, "pi-java-dist", "target", "dist");
const source = path.join(distDir, `pi-java-${version}-${platform}-${arch}`);
const jar = path.join(repo, "pi-java-dist", "target", "pi-java.jar");
const target = path.join(repo, "pi-java-dist", "target", "desktop-resources");

fs.rmSync(target, { recursive: true, force: true });
fs.mkdirSync(target, { recursive: true });

if (fs.existsSync(source)) {
    fs.cpSync(source, target, { recursive: true });
    console.log(`[desktop] backend resources: ${source}`);
} else if (fs.existsSync(jar)) {
    fs.copyFileSync(jar, path.join(target, "pi-java.jar"));
    console.warn(`[desktop] dist runtime not found; bundled jar only. Run ./dist.sh ${platform}-${arch} for a full app.`);
} else {
    throw new Error("pi-java.jar not found; run Maven package and dist.sh first");
}

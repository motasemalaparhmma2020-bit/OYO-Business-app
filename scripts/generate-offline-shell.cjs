// Build-only script; only immutable static output is cached, never user data.
const fs = require("node:fs");
const path = require("node:path");
const [root, sha, template] = process.argv.slice(2);
if (!root || !/^[a-f0-9]{40}$/.test(sha || "") || !template) throw Error("Invalid build arguments");
function walk(dir) {
  return fs.readdirSync(dir, {withFileTypes: true}).flatMap(entry => {
    const full = path.join(dir, entry.name);
    return entry.isDirectory() ? walk(full) : entry.isFile() ? [full] : [];
  });
}
const files = walk(root).map(file => path.relative(root,file).split(path.sep).join("/"))
  .filter(file => !["sw.js","_headers","version.txt"].includes(file) && !file.endsWith(".map"))
  .map(file => "/" + file.split("/").map(encodeURIComponent).join("/")).sort();
if (!files.includes("/index.html") || !files.some(file => file.endsWith(".wasm"))) throw Error("Incomplete offline shell");
fs.writeFileSync(path.join(root,"sw.js"),
  "const BUILD_COMMIT = " + JSON.stringify(sha) + ";\nconst PRECACHE = " + JSON.stringify(files) + ";\n" +
  fs.readFileSync(template,"utf8"));
console.log("Offline manifest:",files.length,"static files");

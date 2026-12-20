// Extracts a per-screen, per-element design inventory from the lynx reference routes.
// Usage: node tools/extract-inventory.mjs <lynx-repo-root> <out-dir>
import fs from "node:fs";
import path from "node:path";

const root = process.argv[2];
const outDir = process.argv[3];
const routesDir = path.join(root, "src", "routes");
const files = fs.readdirSync(routesDir).filter((f) => f.endsWith(".tsx"));

/** Scan a JSX opening tag from `start` (index of '<'), respecting braces/quotes. */
function readTag(src, start) {
  let i = start + 1;
  let quote = null;
  let depth = 0;
  while (i < src.length) {
    const ch = src[i];
    if (quote) {
      if (ch === quote && src[i - 1] !== "\\") quote = null;
    } else if (ch === '"' || ch === "'" || ch === "`") {
      quote = ch;
    } else if (ch === "{") depth++;
    else if (ch === "}") depth = Math.max(0, depth - 1);
    else if (ch === ">" && depth === 0) {
      const selfClosing = src[i - 1] === "/";
      const attrs = src.slice(start + 1 + src.slice(start + 1).indexOf(" "), i - (selfClosing ? 1 : 0));
      return { attrsStart: start, attrsEnd: i, attrs, selfClosing, end: i + 1 };
    }
    i++;
  }
  return null;
}

function tagNameAt(src, start) {
  const m = /^<\s*([A-Za-z][\w.]*)/.exec(src.slice(start, start + 60));
  return m ? m[1] : null;
}

function cleanText(s) {
  let prev;
  let out = s;
  do {
    prev = out;
    out = out.replace(/\{[^{}]*\}/g, " ");
  } while (out !== prev);
  return out
    .replace(/<[^>]+>/g, " ")
    .replace(/&nbsp;/g, " ")
    .replace(/&amp;/g, "&")
    .replace(/\s+/g, " ")
    .trim();
}

function attrValue(attrs, name) {
  const re = new RegExp(`\\b${name}\\s*=\\s*"([^"]*)"`);
  const m = re.exec(attrs);
  if (m) return m[1];
  const re2 = new RegExp(`\\b${name}\\s*=\\s*\\{` + "`([^`]*)`" + "\\}");
  const m2 = re2.exec(attrs);
  return m2 ? m2[1] : null;
}

function findElements(src, tag) {
  const results = [];
  let idx = 0;
  const needle = "<" + tag;
  while ((idx = src.indexOf(needle, idx)) !== -1) {
    const after = src[idx + needle.length];
    if (after && !/[\s/>]/.test(after)) {
      idx += needle.length;
      continue;
    }
    const open = readTag(src, idx);
    if (!open) break;
    const attrs = src.slice(idx + needle.length, open.attrsEnd - (open.selfClosing ? 1 : 0));
    let children = "";
    if (!open.selfClosing) {
      const close = src.indexOf("</" + tag, open.end);
      if (close !== -1) children = src.slice(open.end, close);
    }
    results.push({ attrs, children, selfClosing: open.selfClosing });
    const closeIdx = open.selfClosing ? open.end : src.indexOf("</" + tag, open.end);
    idx = closeIdx === -1 ? open.end : closeIdx + 1;
  }
  return results;
}

function targetOf(text) {
  const t = /to:\s*"([^"]+)"/.exec(text) || /to\s*=\s*"([^"]+)"/.exec(text);
  if (t) return t[1];
  const cs = /comingSoon\(\s*"([^"]+)"\s*\)/.exec(text);
  if (cs) return `comingSoon: ${cs[1]}`;
  const nav = /navigate\(\s*\{\s*to:\s*"([^"]+)"/.exec(text);
  if (nav) return nav[1];
  return "";
}

const TAB_LABELS = { home: "الرئيسية", sales: "المبيعات", inventory: "المخزون", reports: "التقارير", more: "المزيد" };
const inventory = [];

for (const file of files.sort()) {
  const route = file.replace(/\.tsx$/, "").replace(/\./g, "/");
  const src = fs.readFileSync(path.join(routesDir, file), "utf8");
  const titleMatch = /title:\s*"([^"]+)"/.exec(src);
  const activeTab = /activeTab="(\w+)"/.exec(src);

  const headerKind = src.includes("<BlueHeader") ? "BlueHeader" : src.includes("<PageHeader") ? "PageHeader" : "—";
  let headerTitle = "";
  if (headerKind === "BlueHeader") {
    const h = findElements(src, "BlueHeader")[0];
    headerTitle = (h && attrValue(h.attrs, "title")) || "";
  } else if (headerKind === "PageHeader") {
    const h = findElements(src, "PageHeader")[0];
    headerTitle = (h && (attrValue(h.attrs, "title") || cleanText(h.children.split("\n")[0] || ""))) || "";
  }

  const elements = [];
  const iconOf = (children) => { const m = /<\s*([A-Z][A-Za-z0-9]+)/.exec(children || ""); return m ? `أيقونة: ${m[1]}` : ""; };
  const push = (kind, label, target, disabled, note) =>
    elements.push({ kind, label: (label || "").trim(), target: target || "", disabled: !!disabled, note: note || "" });

  for (const el of findElements(src, "BigButton")) {
    const disabled = /disabled=\{?[^}]*\}?/.test(el.attrs);
    push("BigButton", cleanText(el.children) || attrValue(el.attrs, "aria-label") || iconOf(el.children), targetOf(el.attrs) || targetOf(el.children), false, (disabled ? "له حالة تعطيل. " : "") + iconOf(el.children));
  }
  for (const el of findElements(src, "Chip")) {
    const label = cleanText(el.children);
    push("Chip", label || "{خيار ديناميكي}", targetOf(el.attrs), false, /active=\{true\}/.test(el.attrs) ? "نشط افتراضياً" : "");
  }
  for (const el of findElements(src, "Link")) {
    push("Link", cleanText(el.children) || attrValue(el.attrs, "aria-label"), attrValue(el.attrs, "to"), false);
  }
  for (const el of findElements(src, "button")) {
    const label = attrValue(el.attrs, "aria-label") || cleanText(el.children);
    push("button", label || iconOf(el.children), targetOf(el.attrs) || targetOf(el.children), false, (/disabled/.test(el.attrs) ? "له حالة تعطيل. " : "") + iconOf(el.children));
  }
  for (const el of findElements(src, "ActionTile")) push("ActionTile", attrValue(el.attrs, "label"), targetOf(el.attrs));
  for (const el of findElements(src, "ServiceTile")) push("ServiceTile", attrValue(el.attrs, "label"), targetOf(el.attrs));
  for (const el of findElements(src, "BottomSheet")) push("BottomSheet", attrValue(el.attrs, "title"), "", false);
  for (const el of findElements(src, "SheetOptions")) push("SheetOptions", "{قائمة خيارات}", "", false);
  for (const el of findElements(src, "EmptyState")) push("EmptyState", attrValue(el.attrs, "title") || cleanText(el.children), "", false);
  for (const el of findElements(src, "SectionTitle")) push("SectionTitle", cleanText(el.children), "", false);
  for (const el of findElements(src, "QtyStepper")) push("QtyStepper", "{± كمية}", "", false);
  for (const el of findElements(src, "Stepper")) push("Stepper", "{خطوات}", "", false);
  const cs = [...src.matchAll(/comingSoon\(\s*"([^"]+)"/g)].map((m) => m[1]);
  for (const label of new Set(cs)) push("comingSoon", label, `comingSoon: ${label}`);

  const components = [...src.matchAll(/\b([A-Z][A-Za-z0-9]+)\b/g)]
    .map((m) => m[1])
    .filter((n) => !["Route", "Link", "Math", "React"].includes(n));
  const importedOyo = /import\s*\{([^}]*)\}\s*from\s*"@\/components\/oyo"/.exec(src);

  inventory.push({
    route: "/" + route.replace(/^index$/, "").replace(/__root$/, "_layout"),
    file,
    pageTitle: titleMatch ? titleMatch[1] : "",
    activeTab: activeTab ? TAB_LABELS[activeTab[1]] || activeTab[1] : "",
    header: { kind: headerKind, title: headerTitle },
    oyoImports: importedOyo ? importedOyo[1].split(",").map((s) => s.trim()).filter(Boolean) : [],
    elements,
  });
}

fs.mkdirSync(outDir, { recursive: true });
fs.writeFileSync(path.join(outDir, "design-inventory.json"), JSON.stringify(inventory, null, 2));

const counts = {};
for (const r of inventory) for (const e of r.elements) counts[e.kind] = (counts[e.kind] || 0) + 1;

const KIND_AR = {
  BigButton: "زر رئيسي", Chip: "شريحة", Link: "رابط", button: "زر", ActionTile: "بلاطة إجراء",
  ServiceTile: "بلاطة خدمة", BottomSheet: "ورقة سفلية", SheetOptions: "خيارات ورقة", EmptyState: "حالة فارغة",
  SectionTitle: "عنوان قسم", QtyStepper: "عدّاد كمية", Stepper: "شريط خطوات", comingSoon: "غير مبني (comingSoon)",
};

let md = `# جرد التصميم — مستخرج آلياً من كود لينكس\n\n`;
md += `المصدر: \`motasemalaparhmma2020-bit/lynx-pixel-to-interface\` — \`src/routes/*.tsx\` (${inventory.length} ملفاً).\n`;
md += `مولَّد بـ\`tools/extract-inventory.mjs\` — لا تُحرّر يدوياً، أعد التشغيل.\n\n`;
md += `## الإجمالي\n\n| النوع | العدد |\n|---|---|\n`;
for (const [k, v] of Object.entries(counts).sort((a, b) => b[1] - a[1])) md += `| ${KIND_AR[k] || k} (${k}) | ${v} |\n`;
md += `\nالمجموع: **${Object.values(counts).reduce((a, b) => a + b, 0)} عنصراً** في ${inventory.length} ملف مسار.\n\n## لكل شاشة\n`;

for (const r of inventory) {
  md += `\n### \`${r.route}\` — ${r.pageTitle || r.file}\n\n`;
  md += `- الترويسة: ${r.header.kind}${r.header.title ? ` — «${r.header.title}»` : ""}\n`;
  if (r.activeTab) md += `- التبويب النشط: ${r.activeTab}\n`;
  if (r.oyoImports.length) md += `- مكونات مستوردة: ${r.oyoImports.join("، ")}\n`;
  if (!r.elements.length) {
    md += `- لا عناصر تفاعلية مستخرجة\n`;
    continue;
  }
  md += `\n| العنصر | النص | الهدف | ملاحظة |\n|---|---|---|---|\n`;
  for (const e of r.elements) {
    md += `| ${KIND_AR[e.kind] || e.kind} | ${e.label || "—"} | ${e.target || "—"} | ${e.note || ""} |\n`;
  }
}

fs.writeFileSync(path.join(outDir, "design-inventory.md"), md);
console.log(JSON.stringify({ routes: inventory.length, elements: Object.values(counts).reduce((a, b) => a + b, 0), counts }, null, 1));

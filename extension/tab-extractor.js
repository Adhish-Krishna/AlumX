/**
 * Self-contained function executed inside a real background LinkedIn profile tab
 * via chrome.scripting.executeScript({ func: extractProfileFromPage, args: [slug] }).
 *
 * All helpers live inside the function because executeScript serializes only the
 * function body across Chrome and Zen/Firefox MV3.
 *
 * Strategy order (all running inside the real www.linkedin.com tab origin):
 *   1. In-tab Voyager Dash REST (same origin, referer, sec-fetch-site, and live
 *      browser cookies as LinkedIn's own JS — reads JSESSIONID from document.cookie)
 *   2. Embedded hydration JSON (<code id^="bpr-guid-"> / hidden JSON <code> tags)
 *   3. Rendered DOM fallback for any still-missing fields
 */
export async function extractProfileFromPage(fallbackSlug) {
  const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
  const PROFILE_DECORATION = "com.linkedin.voyager.dash.deco.identity.profile.FullProfile-77";
  const PAGE_SIZE = "100";

  function isPlainObject(v) {
    return v !== null && typeof v === "object" && !Array.isArray(v);
  }

  function cleanText(v) {
    if (typeof v !== "string") return null;
    const t = v.replace(/\s+/g, " ").trim();
    return t.length > 0 ? t : null;
  }

  function sanitizeHttps(url) {
    if (typeof url !== "string") return null;
    const t = url.trim();
    if (!t.startsWith("https://") || t.length > 2048) return null;
    return t;
  }

  function truncate(v, max) {
    if (v === null || v === undefined) return null;
    return v.length <= max ? v : v.slice(0, max);
  }

  function asInt(v) {
    if (typeof v === "number" && Number.isFinite(v)) return Math.trunc(v);
    if (typeof v === "string" && /^\s*\d{4}\s*$/.test(v)) return Number.parseInt(v.trim(), 10);
    return null;
  }

  function textField(item, key) {
    const direct = cleanText(item?.[key]);
    if (direct) return direct;
    const multiKey = `multiLocale${key.charAt(0).toUpperCase()}${key.slice(1)}`;
    const localized = item?.[multiKey];
    if (isPlainObject(localized)) {
      for (const value of Object.values(localized)) {
        const found = cleanText(value);
        if (found) return found;
      }
    }
    return null;
  }

  function extractYear(dateObj) {
    return isPlainObject(dateObj) ? asInt(dateObj.year) : null;
  }

  function extractDateYear(item, edge) {
    const span = isPlainObject(item?.dateRange)
      ? item.dateRange
      : isPlainObject(item?.timePeriod)
        ? item.timePeriod
        : null;
    return span ? extractYear(span[edge]) : null;
  }

  function findVectorImage(node, depth = 0) {
    if (depth > 8 || node === null || node === undefined) return null;
    if (isPlainObject(node)) {
      if ("rootUrl" in node && "artifacts" in node) return node;
      if (isPlainObject(node.vectorImage)) {
        const hit = findVectorImage(node.vectorImage, depth + 1);
        if (hit) return hit;
      }
      for (const val of Object.values(node)) {
        const hit = findVectorImage(val, depth + 1);
        if (hit) return hit;
      }
    } else if (Array.isArray(node)) {
      for (const item of node) {
        const hit = findVectorImage(item, depth + 1);
        if (hit) return hit;
      }
    }
    return null;
  }

  function largestImageUrl(node) {
    const vector = findVectorImage(node, 0);
    if (!vector) return null;
    const root = cleanText(vector.rootUrl);
    if (!root || !Array.isArray(vector.artifacts)) return null;
    let bestUrl = null;
    let bestWidth = -1;
    for (const art of vector.artifacts) {
      if (!isPlainObject(art)) continue;
      const seg = cleanText(art.fileIdentifyingUrlPathSegment);
      if (!seg) continue;
      const w = asInt(art.width) ?? (typeof art.width === "number" ? art.width : 0);
      if (bestUrl === null || w >= bestWidth) {
        bestWidth = w;
        bestUrl = root + seg;
      }
    }
    return sanitizeHttps(bestUrl);
  }

  function formatEducationSummary(entries) {
    if (!Array.isArray(entries) || entries.length === 0) {
      return { summary: null, graduationYear: null };
    }
    let fallbackYear = null;
    const parts = [];
    for (const e of entries) {
      const yr = e.endYear ?? e.startYear ?? null;
      if (fallbackYear === null && yr !== null) fallbackYear = yr;
      let line = "";
      if (e.degree) line += e.degree;
      if (e.fieldOfStudy) line += `${line ? " - " : ""}${e.fieldOfStudy}`;
      if (e.school) line += `${line ? ", " : ""}${e.school}`;
      if (e.startYear !== null || e.endYear !== null) {
        line += ` (${e.startYear ?? "?"}-${e.endYear ?? "?"})`;
      }
      if (line) parts.push(line);
    }
    return {
      summary: parts.length > 0 ? parts.join(" | ") : null,
      graduationYear: fallbackYear
    };
  }

  function ensureSingleLatest(positions) {
    if (positions.length === 0) return positions;
    if (positions.some((p) => p.latest)) return positions;
    return [{ ...positions[0], latest: true }, ...positions.slice(1)];
  }

  // --- Lightweight normalized+json resolver (matches VoyagerNormalizer.java) ---
  function buildIndex(payload) {
    const index = new Map();
    if (!payload || !Array.isArray(payload.included)) return index;
    for (const item of payload.included) {
      if (isPlainObject(item) && typeof item.entityUrn === "string" && item.entityUrn.trim()) {
        index.set(item.entityUrn, item);
      }
    }
    return index;
  }

  function resolveNormalized(payload) {
    if (!payload || !isPlainObject(payload.data)) return {};
    const index = buildIndex(payload);
    let budget = 200_000;

    function walk(node, depth, path) {
      if (depth > 24 || budget <= 0) return node;
      if (Array.isArray(node)) return node.map((item) => walk(item, depth + 1, path));
      if (!isPlainObject(node)) return node;
      budget -= 1;
      const out = {};
      for (const [k, v] of Object.entries(node)) {
        if (k.startsWith("*")) {
          out[k.slice(1)] = expand(v, depth + 1, path);
        } else {
          out[k] = walk(v, depth + 1, path);
        }
      }
      return out;
    }

    function expand(val, depth, path) {
      if (typeof val === "string") {
        if (path.has(val)) return { entityUrn: val, $ref_cycle: true };
        const target = index.get(val);
        if (!target) return { entityUrn: val, $unresolved: true };
        const nextPath = new Set(path);
        nextPath.add(val);
        return walk(target, depth, nextPath);
      }
      if (Array.isArray(val)) return val.map((item) => expand(item, depth + 1, path));
      return walk(val, depth + 1, path);
    }

    const out = walk(payload.data, 0, new Set());
    return isPlainObject(out) ? out : {};
  }

  function elementsOf(payload) {
    if (!isPlainObject(payload)) return [];
    for (const key of ["elements", "*elements"]) {
      if (Array.isArray(payload[key])) return payload[key].filter(isPlainObject);
    }
    if (isPlainObject(payload.data)) return elementsOf(payload.data);
    return [];
  }

  function getCsrfTokenFromDocumentCookie() {
    const raw = document.cookie || "";
    const match = raw.match(/(?:^|;\s*)JSESSIONID=([^;]+)/);
    if (!match) return null;
    return match[1].replace(/^"|"$/g, "").trim() || null;
  }

  async function inTabVoyagerGet(path, params, csrfToken) {
    const url = new URL(`https://www.linkedin.com/voyager/api/${path}`);
    if (params) {
      for (const [k, v] of Object.entries(params)) {
        url.searchParams.set(k, v);
      }
    }
    const res = await fetch(url.toString(), {
      method: "GET",
      credentials: "include",
      headers: {
        Accept: "application/vnd.linkedin.normalized+json+2.1",
        "csrf-token": csrfToken,
        "x-li-lang": "en_US",
        "x-restli-protocol-version": "2.0.0"
      }
    });
    if (res.status === 429 || res.status === 999 || res.status === 401 || res.status === 403) {
      const err = new Error(`Voyager HTTP ${res.status}`);
      err.status = res.status;
      throw err;
    }
    if (!res.ok) {
      const err = new Error(`Voyager HTTP ${res.status}`);
      err.status = res.status;
      throw err;
    }
    return res.json();
  }

  function parseDashPositions(groupsPayload, positionsPayload) {
    const rawPositions = elementsOf(positionsPayload);
    const built = [];
    const byCompany = new Map();

    for (const item of rawPositions) {
      const title = truncate(textField(item, "title"), 255);
      const company = truncate(textField(item, "companyName"), 255);
      if (!title || !company) continue;
      const logo = largestImageUrl(item.company);
      const endYear = extractDateYear(item, "end");
      const pos = { company, logo, title, latest: endYear === null };
      built.push(pos);
      const key = cleanText(item.companyUrn) || company;
      if (!byCompany.has(key)) byCompany.set(key, []);
      byCompany.get(key).push(pos);
    }

    const groups = elementsOf(groupsPayload);
    if (groups.length === 0) return ensureSingleLatest(built);

    const out = [];
    const claimed = new Set();
    for (const g of groups) {
      const companyUrn = cleanText(g.companyUrn);
      if (!companyUrn) continue;
      const roles = byCompany.get(companyUrn);
      if (!roles || roles.length === 0) continue;
      claimed.add(companyUrn);
      const groupCompany = truncate(textField(g, "companyName"), 255);
      for (const role of roles) {
        out.push({
          company: groupCompany || role.company,
          logo: role.logo,
          title: role.title,
          latest: role.latest
        });
      }
    }
    for (const [key, roles] of byCompany.entries()) {
      if (!claimed.has(key)) out.push(...roles);
    }
    return ensureSingleLatest(out);
  }

  function parseDashEducations(payload) {
    const out = [];
    for (const item of elementsOf(payload)) {
      const school = textField(item, "schoolName");
      const degree = textField(item, "degreeName");
      const fieldOfStudy = textField(item, "fieldOfStudy");
      const startYear = extractDateYear(item, "start");
      const endYear = extractDateYear(item, "end");
      if (school || degree || fieldOfStudy) {
        out.push({ school, degree, fieldOfStudy, startYear, endYear });
      }
    }
    return out;
  }

  function findProfileInNormalized(payload, wantedSlug) {
    const included = Array.isArray(payload?.included) ? payload.included : [];
    const profiles = included.filter(
      (item) =>
        isPlainObject(item) &&
        typeof item.$type === "string" &&
        item.$type.endsWith(".Profile") &&
        (item.firstName || item.publicIdentifier)
    );
    const slugLower = (wantedSlug || "").toLowerCase();
    return (
      profiles.find((p) => (p.publicIdentifier || "").toLowerCase() === slugLower) ||
      profiles.find((p) => p.firstName && p.lastName) ||
      profiles[0] ||
      null
    );
  }

  function fatalResultFromError(err) {
    const status = err?.status;
    if (status === 429) {
      return {
        ok: false,
        code: "RATE_LIMITED",
        fatal: true,
        error: "LinkedIn rate limited (HTTP 429). Wait a while, then click Resume."
      };
    }
    if (status === 999) {
      return {
        ok: false,
        code: "BLOCKED",
        fatal: true,
        error: "LinkedIn blocked this request (HTTP 999). Check LinkedIn in a tab, then click Resume."
      };
    }
    if (status === 401 || status === 403) {
      return {
        ok: false,
        code: "SESSION_REJECTED",
        fatal: true,
        error: `LinkedIn session rejected (HTTP ${status}). Sign in on LinkedIn, then click Resume.`
      };
    }
    return null;
  }

  async function extractViaInTabVoyager(knownProfileUrn) {
    const csrfToken = getCsrfTokenFromDocumentCookie();
    if (!csrfToken) return null;

    let profileUrn = knownProfileUrn || null;
    let fullName = null;
    let profilePic = null;

    try {
      const idPayload = await inTabVoyagerGet(
        "identity/dash/profiles",
        {
          q: "memberIdentity",
          memberIdentity: fallbackSlug,
          decorationId: PROFILE_DECORATION
        },
        csrfToken
      );
      const entity = findProfileInNormalized(idPayload, fallbackSlug);
      if (entity) {
        profileUrn = cleanText(entity.entityUrn) || profileUrn;
        const first = cleanText(entity.firstName);
        const last = cleanText(entity.lastName);
        fullName = truncate([first, last].filter(Boolean).join(" ") || null, 255);
        profilePic = largestImageUrl(entity.profilePicture) || largestImageUrl(entity.picture);
      }
    } catch (err) {
      const fatal = fatalResultFromError(err);
      if (fatal) return { fatal };
      // Continue if we already have profileUrn from embedded JSON.
    }

    if (!profileUrn) {
      return fullName || profilePic ? { fullName, profilePic, positions: [], educations: [] } : null;
    }

    let positions = [];
    let educations = [];

    try {
      const eduPayload = await inTabVoyagerGet(
        "identity/dash/profileEducations",
        { q: "viewee", profileUrn, count: PAGE_SIZE },
        csrfToken
      );
      const resolvedEdu = resolveNormalized(eduPayload);
      educations = parseDashEducations(Object.keys(resolvedEdu).length > 0 ? resolvedEdu : eduPayload);
    } catch (err) {
      const fatal = fatalResultFromError(err);
      if (fatal) return { fatal };
      // Fall through to embedded JSON / DOM fallback.
    }

    try {
      const [groupsPayload, rolesPayload] = await Promise.all([
        inTabVoyagerGet("identity/dash/profilePositionGroups", { q: "viewee", profileUrn, count: PAGE_SIZE }, csrfToken),
        inTabVoyagerGet("identity/dash/profilePositions", { q: "viewee", profileUrn, count: PAGE_SIZE }, csrfToken)
      ]);
      const resolvedGroups = resolveNormalized(groupsPayload);
      const resolvedRoles = resolveNormalized(rolesPayload);
      positions = parseDashPositions(
        Object.keys(resolvedGroups).length > 0 ? resolvedGroups : groupsPayload,
        Object.keys(resolvedRoles).length > 0 ? resolvedRoles : rolesPayload
      );
    } catch (err) {
      const fatal = fatalResultFromError(err);
      if (fatal) return { fatal };
      // Fall through to embedded JSON / DOM fallback.
    }

    return { fullName, profilePic, positions, educations };
  }

  function checkBlockedOrMissing() {
    const href = (location.href || "").toLowerCase();
    if (
      href.includes("/login") ||
      href.includes("/uas/") ||
      href.includes("/authwall") ||
      href.includes("/checkpoint") ||
      href.includes("/challenge")
    ) {
      return { ok: false, code: "SESSION_REJECTED", fatal: true, error: "Sign in or finish the check in LinkedIn." };
    }
    const bodyText = (document.body?.innerText || "").slice(0, 1500).toLowerCase();
    if (
      bodyText.includes("this page doesn't exist") ||
      bodyText.includes("this page doesn’t exist") ||
      bodyText.includes("page not found")
    ) {
      return { ok: false, code: "NOT_FOUND", fatal: false, error: "Profile not found." };
    }
    return null;
  }

  // --- Strategy 2: Embedded hydration JSON inside <code> tags ---
  function extractFromEmbeddedJson() {
    const byUrn = new Map();
    const profiles = [];
    const positionGroups = [];
    const rawPositions = [];
    const rawEducations = [];

    const codeNodes = document.querySelectorAll('code[id^="bpr-guid-"], code');
    for (const node of codeNodes) {
      const txt = node.textContent;
      if (!txt || txt.length < 20 || !txt.includes('"included"')) continue;
      let parsed;
      try {
        parsed = JSON.parse(txt);
      } catch {
        continue;
      }
      const included = Array.isArray(parsed?.included) ? parsed.included : null;
      if (!included) continue;
      for (const item of included) {
        if (!isPlainObject(item)) continue;
        if (typeof item.entityUrn === "string") {
          byUrn.set(item.entityUrn, item);
        }
        const type = typeof item.$type === "string" ? item.$type : "";
        if (type.endsWith(".Profile") && (item.firstName || item.publicIdentifier)) {
          profiles.push(item);
        } else if (type.endsWith(".PositionGroup")) {
          positionGroups.push(item);
        } else if (type.endsWith(".Position")) {
          rawPositions.push(item);
        } else if (type.endsWith(".Education")) {
          rawEducations.push(item);
        }
      }
    }

    if (profiles.length === 0 && rawPositions.length === 0 && rawEducations.length === 0) {
      return null;
    }

    const wantedSlug = (fallbackSlug || "").toLowerCase();
    const profileEntity =
      profiles.find((p) => (p.publicIdentifier || "").toLowerCase() === wantedSlug) ||
      profiles.find((p) => p.firstName && p.lastName) ||
      profiles[0] ||
      null;

    const profileUrn = profileEntity ? cleanText(profileEntity.entityUrn) : null;
    const fullName = profileEntity
      ? truncate([cleanText(profileEntity.firstName), cleanText(profileEntity.lastName)].filter(Boolean).join(" ") || null, 255)
      : null;
    const profilePic = profileEntity
      ? largestImageUrl(profileEntity.profilePicture) || largestImageUrl(profileEntity.picture)
      : null;

    const groupCompanyNameByUrn = new Map();
    for (const g of positionGroups) {
      if (typeof g.companyUrn === "string") {
        const name = cleanText(g.companyName);
        if (name) groupCompanyNameByUrn.set(g.companyUrn, name);
      }
    }

    const positions = [];
    const seenPos = new Set();
    for (const p of rawPositions) {
      const title = truncate(textField(p, "title"), 255);
      const companyUrn = typeof p.companyUrn === "string" ? p.companyUrn : (typeof p["*company"] === "string" ? p["*company"] : null);
      const companyEntity = companyUrn ? byUrn.get(companyUrn) : null;
      const company = truncate(
        textField(p, "companyName") ||
          (companyUrn ? groupCompanyNameByUrn.get(companyUrn) : null) ||
          (companyEntity ? cleanText(companyEntity.name) : null),
        255
      );
      if (!title || !company) continue;
      const dedupKey = `${company.toLowerCase()}|${title.toLowerCase()}`;
      if (seenPos.has(dedupKey)) continue;
      seenPos.add(dedupKey);

      const logo = companyEntity ? largestImageUrl(companyEntity.logo || companyEntity.logoResolutionResult) : largestImageUrl(p.company);
      const endYear = extractDateYear(p, "end");
      positions.push({ company, logo, title, latest: endYear === null });
    }

    const educations = [];
    const seenEdu = new Set();
    for (const e of rawEducations) {
      const schoolEntity = typeof e["*school"] === "string" ? byUrn.get(e["*school"]) : null;
      const school = textField(e, "schoolName") || (schoolEntity ? cleanText(schoolEntity.name) : null);
      const degree = textField(e, "degreeName");
      const fieldOfStudy = textField(e, "fieldOfStudy");
      const startYear = extractDateYear(e, "start");
      const endYear = extractDateYear(e, "end");
      if (!school && !degree && !fieldOfStudy) continue;
      const dedupKey = `${(school || "").toLowerCase()}|${(degree || "").toLowerCase()}|${startYear || ""}|${endYear || ""}`;
      if (seenEdu.has(dedupKey)) continue;
      seenEdu.add(dedupKey);
      educations.push({ school, degree, fieldOfStudy, startYear, endYear });
    }

    return {
      profileUrn,
      fullName,
      profilePic,
      positions: ensureSingleLatest(positions),
      educations
    };
  }

  // --- Strategy 3: DOM fallback reading the rendered LinkedIn profile ---
  function visibleLines(container) {
    const out = [];
    const nodes = container.querySelectorAll('span[aria-hidden="true"]');
    for (const n of nodes) {
      const t = cleanText(n.textContent);
      if (t) out.push(t);
    }
    if (out.length >= 2) return out;
    const raw = typeof container.innerText === "string" ? container.innerText : (container.textContent || "");
    const seen = new Set(out);
    for (const line of raw.split(/\r?\n/)) {
      const t = cleanText(line);
      if (t && !seen.has(t)) {
        seen.add(t);
        out.push(t);
      }
    }
    return out;
  }

  function findSectionByAnchor(anchorId, headingText) {
    const anchor = document.getElementById(anchorId);
    if (anchor) {
      const sec = anchor.closest("section");
      if (sec) return sec;
    }
    const target = headingText.toLowerCase();
    const sections = document.querySelectorAll("section");
    for (const sec of sections) {
      const heading = sec.querySelector("h2, h3");
      const text = cleanText(heading?.textContent)?.toLowerCase() || "";
      if (text === target || text.startsWith(`${target} `) || text.startsWith(`${target}\n`)) {
        return sec;
      }
    }
    return null;
  }

  function nameFromTitleOrMeta() {
    const rawTitle = (document.title || "").replace(/^\(\d+\)\s*/, "").trim();
    const titlePart = rawTitle.split(/\s*[|\-–]\s*/)[0]?.trim() || "";
    if (titlePart && !/^(linkedin|feed|sign in|log in|join linkedin)$/i.test(titlePart)) {
      return truncate(titlePart, 255);
    }
    const ogTitle = document.querySelector?.('meta[property="og:title"]')?.getAttribute("content");
    if (ogTitle) {
      const part = ogTitle.split(/\s*[|\-–]\s*/)[0]?.trim() || "";
      if (part && !/^(linkedin|sign in|log in)$/i.test(part)) {
        return truncate(part, 255);
      }
    }
    return null;
  }

  function parseYears(text) {
    if (!text) return { startYear: null, endYear: null };
    const years = [...text.matchAll(/\b(19|20)\d{2}\b/g)].map((m) => Number.parseInt(m[0], 10));
    if (years.length === 0) return { startYear: null, endYear: null };
    if (years.length === 1) {
      return /\bpresent\b/i.test(text)
        ? { startYear: years[0], endYear: null }
        : { startYear: null, endYear: years[0] };
    }
    return { startYear: years[0], endYear: years[years.length - 1] };
  }

  function extractFromDom() {
    const h1 =
      document.querySelector("main h1") ||
      document.querySelector("h1.text-heading-xlarge") ||
      document.querySelector("h1");
    const fullName =
      (h1 ? truncate(cleanText(h1.textContent), 255) : null) || nameFromTitleOrMeta();

    let profilePic = null;
    const picCandidates = [
      document.querySelector("img.pv-top-card-profile-picture__image--show"),
      document.querySelector('main section img[src*="profile-displayphoto"]'),
      document.querySelector('img[src*="profile-displayphoto"]'),
      document.querySelector('main section img[alt][src^="https://media.licdn.com/dms/image/"]')
    ];
    for (const img of picCandidates) {
      const src = img ? sanitizeHttps(img.getAttribute("src")) : null;
      if (src) {
        profilePic = src;
        break;
      }
    }

    const positions = [];
    const expSection = findSectionByAnchor("experience", "Experience");
    if (expSection) {
      let items = expSection.querySelectorAll("li.artdeco-list__item, div[data-view-name='profile-component-entity']");
      if (!items || items.length === 0) items = expSection.querySelectorAll("ul > li");
      const seen = new Set();
      for (const item of items) {
        const lines = visibleLines(item);
        if (lines.length < 2) continue;
        const title = truncate(lines[0], 255);
        const company = truncate(cleanText(lines[1].split("·")[0]), 255);
        if (!title || !company) continue;
        const dedupKey = `${company.toLowerCase()}|${title.toLowerCase()}`;
        if (seen.has(dedupKey)) continue;
        seen.add(dedupKey);
        const logoImg = item.querySelector('img[src^="https://"]');
        const logo = logoImg ? sanitizeHttps(logoImg.getAttribute("src")) : null;
        positions.push({ company, logo, title, latest: /\bpresent\b/i.test(lines.join(" ")) });
      }
    }

    const educations = [];
    const eduSection = findSectionByAnchor("education", "Education");
    if (eduSection) {
      let items = eduSection.querySelectorAll("li.artdeco-list__item, div[data-view-name='profile-component-entity']");
      if (!items || items.length === 0) items = eduSection.querySelectorAll("ul > li");
      const seen = new Set();
      for (const item of items) {
        const lines = visibleLines(item);
        if (lines.length === 0) continue;
        const school = cleanText(lines[0]);
        let degree = null;
        let fieldOfStudy = null;
        let dateLine = "";
        for (let i = 1; i < lines.length; i += 1) {
          const line = lines[i];
          if (/\b(19|20)\d{2}\b/.test(line) && !dateLine) {
            dateLine = line;
            continue;
          }
          if (!degree && !line.toLowerCase().startsWith("grade:")) {
            const parts = line.split(",").map((s) => s.trim()).filter(Boolean);
            degree = cleanText(parts[0]) || null;
            fieldOfStudy = cleanText(parts.slice(1).join(", ")) || null;
          }
        }
        const { startYear, endYear } = parseYears(dateLine || lines.join(" "));
        if (!school && !degree && !fieldOfStudy) continue;
        const dedupKey = `${(school || "").toLowerCase()}|${(degree || "").toLowerCase()}|${startYear || ""}|${endYear || ""}`;
        if (seen.has(dedupKey)) continue;
        seen.add(dedupKey);
        educations.push({ school, degree, fieldOfStudy, startYear, endYear });
      }
    }

    return {
      fullName,
      profilePic,
      positions: ensureSingleLatest(positions),
      educations
    };
  }

  async function waitForProfileReady(maxWaitMs = 10_000) {
    const start = Date.now();
    while (Date.now() - start < maxWaitMs) {
      const problem = checkBlockedOrMissing();
      if (problem) return problem;
      const hasH1 = Boolean(document.querySelector("main h1, h1.text-heading-xlarge, h1"));
      const hasSections = document.querySelectorAll("section").length >= 2;
      const hasEmbedded = [...document.querySelectorAll("code")].some((c) => {
        const t = c.textContent;
        return t && t.length > 100 && t.includes('"included"');
      });
      if (hasH1 || hasEmbedded || (hasSections && nameFromTitleOrMeta())) {
        return null;
      }
      await sleep(300);
    }
    return checkBlockedOrMissing();
  }

  // --- Execution flow ---
  const initialProblem = await waitForProfileReady(10_000);
  if (initialProblem) return initialProblem;

  // Read embedded JSON first to grab profileUrn without waiting for scroll.
  const jsonData = extractFromEmbeddedJson();

  // Primary for experience & education: in-tab Voyager Dash fetch (same-origin, real browser session).
  const voyagerData = await extractViaInTabVoyager(jsonData?.profileUrn || null);
  if (voyagerData?.fatal) {
    return voyagerData.fatal;
  }

  // Only scroll & run DOM fallback if any section is still missing.
  let domData = null;
  const needName = !(voyagerData?.fullName || jsonData?.fullName);
  const needPic = !(voyagerData?.profilePic || jsonData?.profilePic);
  const needPos = !(voyagerData?.positions?.length || jsonData?.positions?.length);
  const needEdu = !(voyagerData?.educations?.length || jsonData?.educations?.length);

  if (needName || needPic || needPos || needEdu) {
    window.scrollTo({ top: document.body.scrollHeight * 0.45, behavior: "instant" });
    await sleep(900);
    window.scrollTo({ top: document.body.scrollHeight * 0.85, behavior: "instant" });
    await sleep(900);
    window.scrollTo({ top: 0, behavior: "instant" });
    await sleep(400);
    domData = extractFromDom();
  }

  const fullName = voyagerData?.fullName || jsonData?.fullName || domData?.fullName || null;
  const profilePic = voyagerData?.profilePic || jsonData?.profilePic || domData?.profilePic || null;
  const positions = voyagerData?.positions?.length
    ? voyagerData.positions
    : jsonData?.positions?.length
      ? jsonData.positions
      : domData?.positions || [];
  const educations = voyagerData?.educations?.length
    ? voyagerData.educations
    : jsonData?.educations?.length
      ? jsonData.educations
      : domData?.educations || [];

  if (!fullName && positions.length === 0 && educations.length === 0) {
    const debug = {
      title: (document.title || "").slice(0, 60),
      h1: Boolean(document.querySelector("h1")),
      sections: document.querySelectorAll("section").length,
      codes: document.querySelectorAll("code").length,
      hasCsrf: Boolean(getCsrfTokenFromDocumentCookie())
    };
    return {
      ok: false,
      code: "FAILED",
      fatal: false,
      error: `Could not read profile (title="${debug.title}", h1=${debug.h1}, sections=${debug.sections}, codes=${debug.codes}, csrf=${debug.hasCsrf}).`
    };
  }

  const eduSummary = formatEducationSummary(educations);
  return {
    ok: true,
    source: voyagerData ? "in-tab-voyager" : jsonData ? "embedded-json" : "dom",
    profile: {
      fullName,
      profilePic,
      educationSummary: eduSummary.summary,
      graduationYear: eduSummary.graduationYear,
      positions,
      educations
    }
  };
}

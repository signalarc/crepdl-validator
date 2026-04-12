/**
 * CREPDL·CHECK — Application JavaScript
 * ISO/IEC 19757-7:2020 Character Repertoire Validator
 *
 * Modules:
 *   init        — DOMContentLoaded wiring
 *   schema      — parse + client-side pre-validation
 *   validate    — REST call + result rendering
 *   render      — DOM builders (table, preview, stats)
 *   tabs        — ARIA tablist navigation
 *   aria        — screen-reader live-region helpers
 *   util        — esc(), readTextFile()
 */

'use strict';

/* ─── Sample content ─────────────────────────────────────────────────────────── */

const SAMPLE_SCHEMA = `<?xml version="1.0" encoding="UTF-8"?>
<union xmlns="http://purl.oclc.org/dsdl/crepdl/ns/structure/2.0">
  <char>U+0009</char>
  <char>U+000A</char>
  <char>U+000D</char>
  <char>U+0020-U+007E</char>
  <char>U+00A0</char>
  <char>U+00C0-U+00FF</char>
  <char>U+2013-U+2014</char>
  <char>U+2018-U+201E</char>
  <char>U+2026</char>
</union>`;

const SAMPLE_TEXT =
`Dia dhuit! Is féidir leat Gaeilge a labhairt anseo.
Tá sé go hálainn inniu — tá an ghrian ag taitneamh.
B'fhéidir go bhfuil tú ag foghlaim na Gaeilge?
Ná bíodh imní ort, beidh sé ceart go leor!

[Non-Irish test]: café, naïve, résumé, ñoño, Ångström, 日本語, Привет, مرحبا 🎉`;

/* ─── Module state ───────────────────────────────────────────────────────────── */
let schemaLoaded = false;

/* ═══════════════════════════════════════════════════════
   INIT
════════════════════════════════════════════════════════ */
document.addEventListener('DOMContentLoaded', () => {
  /* Pre-fill with samples */
  document.getElementById('schemaInput').value = SAMPLE_SCHEMA;
  document.getElementById('textInput').value   = SAMPLE_TEXT;
  updateCharCount();

  /* Live character counter */
  document.getElementById('textInput').addEventListener('input', updateCharCount);

  /* Invalidate schema when the textarea is edited */
  document.getElementById('schemaInput').addEventListener('input', () => {
    schemaLoaded = false;
    setSchemaStatus(false);
    setValidateEnabled(false);
  });

  /* Schema file upload */
  document.getElementById('schemaFileInput').addEventListener('change', e => {
    const file = e.target.files[0];
    if (!file) return;
    readTextFile(file, content => {
      document.getElementById('schemaInput').value = content;
      schemaLoaded = false;
      setSchemaStatus(false);
      setValidateEnabled(false);
      announce(`Schema file "${file.name}" loaded — click Parse Schema to continue.`);
    });
  });

  /* Text file upload */
  document.getElementById('textFileInput').addEventListener('change', e => {
    const file = e.target.files[0];
    if (!file) return;
    readTextFile(file, content => {
      document.getElementById('textInput').value = content;
      updateCharCount();
      announce(`Text file "${file.name}" loaded. ${[...content].length.toLocaleString()} characters ready.`);
    });
  });

  /* Keyboard navigation for ARIA tablist (arrow keys per spec) */
  document.getElementById('tabBar').addEventListener('keydown', onTabKeydown);
});

/* ═══════════════════════════════════════════════════════
   ARIA HELPERS
════════════════════════════════════════════════════════ */
function announce(message, assertive = false) {
  const el = document.getElementById(assertive ? 'liveAlert' : 'liveRegion');
  el.textContent = '';
  requestAnimationFrame(() => { el.textContent = message; });
}

/* ═══════════════════════════════════════════════════════
   UTILITIES
════════════════════════════════════════════════════════ */
function readTextFile(file, callback) {
  const reader = new FileReader();
  reader.onload = e => callback(e.target.result);
  reader.readAsText(file);
}

function updateCharCount() {
  const text  = document.getElementById('textInput').value;
  const count = [...text].length;
  document.getElementById('charCount').textContent =
    count.toLocaleString() + ' character' + (count !== 1 ? 's' : '');
}

function setValidateEnabled(enabled) {
  const btn = document.getElementById('validateBtn');
  btn.disabled = !enabled;
  btn.setAttribute('aria-disabled', String(!enabled));
}

function setSchemaStatus(ok) {
  const el = document.getElementById('schemaStatus');
  el.className = 'status-chip ' + (ok ? 'loaded' : 'unloaded');
  el.textContent = ok ? '✓ Schema loaded' : '⚠ Not loaded';
  el.setAttribute('aria-label', 'Schema status: ' + (ok ? 'loaded' : 'not loaded'));
}

function clearSchemaMessages() {
  const errEl = document.getElementById('schemaErrorMsg');
  errEl.textContent = '';
  errEl.style.display = 'none';
  document.getElementById('schemaWarnings').innerHTML = '';
}

function showSchemaError(message) {
  schemaLoaded = false;
  setSchemaStatus(false);
  setValidateEnabled(false);
  const errEl = document.getElementById('schemaErrorMsg');
  errEl.textContent = message;
  errEl.style.display = 'flex';
  announce(message, true);
}

/** Minimal HTML escape — used in all DOM string-building */
function esc(str) {
  if (str == null) return '';
  return String(str)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

/* ═══════════════════════════════════════════════════════
   SCHEMA PARSING  (client-side pre-validation)
════════════════════════════════════════════════════════ */

/**
 * getElementsByTagNameNS('*', localName) handles both:
 *   - namespaced XML  (<char xmlns="..."/>)
 *   - namespace-free XML (<char/>)
 * querySelectorAll('char') fails silently when a default namespace is declared.
 */
function xmlGetAll(doc, localName) {
  return Array.from(doc.getElementsByTagNameNS('*', localName));
}

function parseSchema() {
  clearSchemaMessages();

  const xml = document.getElementById('schemaInput').value.trim();

  if (!xml) {
    showSchemaError('Schema is empty. Paste a CREPDL XML schema to continue.');
    return;
  }

  const parser = new DOMParser();
  const doc    = parser.parseFromString(xml, 'application/xml');

  // Check for parse errors
  if (doc.getElementsByTagNameNS('http://www.mozilla.org/newlayout/xml/parsererror.xml', 'parsererror').length > 0
      || doc.querySelector('parsererror')) {
    showSchemaError('XML syntax error — check for malformed tags or missing quotes.');
    return;
  }

  const root    = doc.documentElement;
  const rootNs  = root.namespaceURI || '';
  const isNewFormat = rootNs === 'http://purl.oclc.org/dsdl/crepdl/ns/structure/2.0';
  const isOldFormat = rootNs === 'http://www.iso.org/ns/crepdl'
                   || root.localName === 'crepdl';

  if (!isNewFormat && !isOldFormat) {
    showSchemaError('Unrecognised CREPDL namespace: ' + (rootNs || '(none)'));
    return;
  }

  const warnings = [];
  let   charCount = 0;
  let   repName   = 'Unnamed';

  if (isNewFormat) {
    // New format: <char>U+XXXX</char> or <char>U+XXXX-U+YYYY</char>
    const charEls = xmlGetAll(doc, 'char');
    charCount = charEls.length;

    if (charCount === 0) {
      showSchemaError('No <char> elements found. The repertoire would be empty.');
      return;
    }

    // Count how many represent ranges vs single codepoints
    let rangeCount  = 0;
    let singleCount = 0;
    charEls.forEach(el => {
      const text = (el.textContent || '').trim();
      if (text.indexOf('-U+') > 0) rangeCount++; else singleCount++;
    });

    document.getElementById('repName').textContent  = root.localName;
    document.getElementById('repCount').textContent =
      `${singleCount} single · ${rangeCount} range definition${rangeCount !== 1 ? 's' : ''}`;

  } else {
    // Old format: <char cp="U+XXXX"/> and <range from=... to=.../>
    const charEls  = xmlGetAll(doc, 'char');
    const rangeEls = xmlGetAll(doc, 'range');
    charCount = charEls.length + rangeEls.length;

    if (charCount === 0) {
      showSchemaError('No <char> or <range> elements found. The repertoire would be empty.');
      return;
    }

    rangeEls.forEach(el => {
      if (!el.getAttribute('from') || !el.getAttribute('to')) {
        warnings.push('<range> element is missing a from or to attribute.');
      }
    });

    const repEl = (xmlGetAll(doc, 'repertoire'))[0] || null;
    repName = repEl ? (repEl.getAttribute('name') || 'Unnamed') : 'Unnamed';

    document.getElementById('repName').textContent  = repName;
    document.getElementById('repCount').textContent =
      `${charEls.length} char · ${rangeEls.length} range definition${charEls.length + rangeEls.length !== 1 ? 's' : ''}`;
  }

  document.getElementById('repBadge').classList.add('visible');

  /* Render warnings */
  const warnContainer = document.getElementById('schemaWarnings');
  warnContainer.innerHTML = warnings.map(w =>
    `<div class="msg-warning">${esc(w)}</div>`
  ).join('');

  schemaLoaded = true;
  setSchemaStatus(true);
  setValidateEnabled(true);

  const warnNote = warnings.length
    ? ` ${warnings.length} warning${warnings.length > 1 ? 's' : ''} noted.`
    : '';
  announce(
    `Schema parsed. Repertoire "${repName}" loaded — ` +
    `${charCount} definitions.${warnNote} ` +
    `You can now validate text.`
  );
}

/* ═══════════════════════════════════════════════════════
   VALIDATION
════════════════════════════════════════════════════════ */
async function doValidate() {
  const schema = document.getElementById('schemaInput').value;
  const text   = document.getElementById('textInput').value;
  const btn    = document.getElementById('validateBtn');

  btn.disabled = true;
  btn.setAttribute('aria-disabled', 'true');
  btn.innerHTML = '<span class="spinner" aria-hidden="true"></span> Validating…';
  announce('Validation in progress, please wait.');

  try {
    const response = await fetch('validate', {
      method:  'POST',
      headers: { 'Content-Type': 'application/json' },
      body:    JSON.stringify({ schema, text })
    });

    const data = await response.json();

    if (!data.ok) {
      announce('Validation failed: ' + data.error, true);
      alert('Validation error:\n\n' + data.error);
      return;
    }

    renderResults(data, text);

    if (data.compliant) {
      announce(
        `Validation complete — Repertoire compliant. ` +
        `All ${(+data.totalCharacters).toLocaleString()} characters are within the permitted repertoire.`
      );
    } else {
      announce(
        `Validation complete — ${data.violationCount.toLocaleString()} ` +
        `violation${data.violationCount !== 1 ? 's' : ''} found. ` +
        `${data.violations.length} distinct code point${data.violations.length !== 1 ? 's' : ''} ` +
        `outside the permitted repertoire.`
      );
    }

  } catch (err) {
    announce('Network error: ' + err.message, true);
    alert('Network error — could not reach the validation endpoint.\n\n' + err.message);
  } finally {
    btn.disabled = false;
    btn.setAttribute('aria-disabled', 'false');
    btn.innerHTML = '▶ Validate Against Repertoire';
  }
}

/* ═══════════════════════════════════════════════════════
   RESULT RENDERING
════════════════════════════════════════════════════════ */
function renderResults(data, text) {
  /* Swap empty-state for results */
  document.getElementById('emptyState').style.display  = 'none';
  const resultsEl = document.getElementById('results');
  resultsEl.style.display = 'flex';
  resultsEl.classList.add('fade-up');

  const { compliant, violationCount, violations, totalCharacters,
          allowedCodePoints, violationRate, repertoireName, messages } = data;

  /* ── Summary bar ── */
  const bar = document.getElementById('summaryBar');
  bar.className = 'result-summary ' + (compliant ? 'ok' : 'err');

  document.getElementById('summaryIcon').textContent = compliant ? '✓' : '✗';

  document.getElementById('summaryTitle').textContent = compliant
    ? 'Repertoire Compliant'
    : `${(+violationCount).toLocaleString()} Violation${violationCount !== 1 ? 's' : ''} Found`;

  document.getElementById('summaryDetail').textContent = compliant
    ? `All ${(+totalCharacters).toLocaleString()} characters are within the permitted repertoire.`
    : `${violations.length} distinct code point${violations.length !== 1 ? 's' : ''} ` +
      `outside the repertoire · ${violationRate}% of text affected`;

  const aside = document.getElementById('summaryAside');
  aside.innerHTML = compliant ? '' :
    `<div class="aside-label">Active Schema</div>` +
    `<div class="aside-value">${esc(repertoireName)}</div>`;

  /* ── Tabs ── */
  const tabBar = document.getElementById('tabBar');
  tabBar.style.display = compliant ? 'none' : 'flex';
  document.getElementById('violCount').textContent =
    compliant ? '' : ` (${(+violationCount).toLocaleString()})`;

  switchTabById('violations');

  /* ── Tab: violations ── */
  document.getElementById('tab-violations').innerHTML = compliant
    ? buildAllValidView(data)
    : buildViolationsTable(data);

  /* ── Tab: preview ── */
  document.getElementById('tab-preview').innerHTML =
    buildAnnotatedPreview(text, violations);

  /* ── Tab: stats ── */
  document.getElementById('tab-stats').innerHTML =
    buildStatsGrid(data);
}

/* ─── Build: all-valid ───────────────────────────────────────────────────────── */
function buildAllValidView({ repertoireName, totalCharacters, allowedCodePoints }) {
  return `
    <div class="all-valid">
      <div class="all-valid-circle" aria-hidden="true">
        <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"/></svg>
      </div>
      <h3 class="all-valid-title">All characters valid</h3>
      <p class="all-valid-body">
        Every code point belongs to the
        <strong>${esc(repertoireName)}</strong> repertoire.<br>
        ${(+totalCharacters).toLocaleString()} characters checked &middot;
        ${(+allowedCodePoints).toLocaleString()} code points permitted.
      </p>
    </div>`;
}

/* ─── Build: violations table ────────────────────────────────────────────────── */
function buildViolationsTable({ violations, messages }) {
  const rows = violations.map(v => {
    const isPrintable = v.codePoint >= 0x20 && v.codePoint !== 0xAD;
    const glyph = isPrintable ? esc(v.character) : '␣';
    const glyphLabel = isPrintable ? esc(v.character) : 'control character';
    return `
      <tr>
        <td>
          <span class="char-glyph" aria-label="Character: ${glyphLabel}">${glyph}</span>
        </td>
        <td class="cp-code">${esc(v.hex)}</td>
        <td class="uni-name">${esc(v.unicodeName)}</td>
        <td class="count-cell">
          <span class="badge badge-red"
                aria-label="${v.count} occurrence${v.count !== 1 ? 's' : ''}">
            ${v.count}&times;
          </span>
        </td>
      </tr>`;
  }).join('');

  return `
    <div class="table-card">
      <table aria-label="Violating code points">
        <caption>
          ${violations.length} unique code point${violations.length !== 1 ? 's' : ''}
          outside the permitted repertoire
        </caption>
        <thead>
          <tr>
            <th scope="col">Character</th>
            <th scope="col">Code Point</th>
            <th scope="col">Unicode Name</th>
            <th scope="col">Occurrences</th>
          </tr>
        </thead>
        <tbody>${rows}</tbody>
      </table>
    </div>
    ${buildMessagesBlock(messages)}`;
}

/* ─── Build: schema messages ─────────────────────────────────────────────────── */
function buildMessagesBlock(messages) {
  if (!messages || Object.keys(messages).length === 0) return '';
  const rows = Object.entries(messages).map(([lang, msg]) => `
    <div class="message-row">
      <span class="badge badge-blue" aria-label="Language: ${esc(lang)}">${esc(lang)}</span>
      <span>${esc(msg)}</span>
    </div>`).join('');
  return `
    <div class="messages-card" role="note" aria-label="Schema validation messages">
      <div class="messages-hd">Schema Validation Messages</div>
      ${rows}
    </div>`;
}

/* ─── Build: annotated preview ───────────────────────────────────────────────── */
function buildAnnotatedPreview(text, violations) {
  const violOffsets = new Set(violations.map(v => v.offset));
  const violMap     = {};
  violations.forEach(v => { violMap[v.offset] = `${v.hex} \u2013 ${v.unicodeName}`; });

  let html   = '';
  let offset = 0;
  for (const ch of [...text]) {
    if (violOffsets.has(offset)) {
      const label = esc(violMap[offset]);
      html += `<span class="vchar"` +
              ` title="Violation: ${label}"` +
              ` aria-label="Violation \u2014 ${esc(ch)}: ${label}">${esc(ch)}</span>`;
    } else {
      html += ch === '\n' ? '\n' : esc(ch);
    }
    offset += ch.length;
  }

  return `
    <div class="preview-legend" aria-hidden="true">
      <span class="legend-swatch">A</span>
      = violation &mdash; wavy underline + tooltip
    </div>
    <p class="sr-only">Annotated text. Violation characters have wavy red underlines
      and tooltips describing the code point.</p>
    <div class="preview-box" aria-label="Annotated text with violations highlighted">${html}</div>`;
}

/* ─── Build: statistics grid ─────────────────────────────────────────────────── */
function buildStatsGrid({ totalCharacters, violationCount, violations,
                           violationRate, allowedCodePoints }) {
  const compliantCount = totalCharacters - violationCount;
  const cards = [
    { label: 'Total Characters',         value: (+totalCharacters).toLocaleString(),  cls: 'c-neutral' },
    { label: 'Total Violations',         value: (+violationCount).toLocaleString(),   cls: 'c-bad' },
    { label: 'Unique Violating CPs',     value: violations.length.toLocaleString(),   cls: 'c-warn' },
    { label: 'Violation Rate',           value: violationRate + '%',                  cls: 'c-bad' },
    { label: 'Permitted Code Points',    value: (+allowedCodePoints).toLocaleString(),cls: 'c-good' },
    { label: 'Compliant Characters',     value: compliantCount.toLocaleString(),      cls: 'c-good' },
  ];

  const html = cards.map(c => {
    const id = 'stat-' + c.label.toLowerCase().replace(/\s+/g, '-');
    return `
      <div class="stat-card" role="listitem">
        <div class="stat-label" id="${id}">${esc(c.label)}</div>
        <div class="stat-value ${esc(c.cls)}" aria-labelledby="${id}">${esc(c.value)}</div>
      </div>`;
  }).join('');

  return `<div class="stats-grid" role="list" aria-label="Validation statistics">${html}</div>`;
}

/* ═══════════════════════════════════════════════════════
   TAB PANEL — ARIA TABLIST PATTERN
════════════════════════════════════════════════════════ */
function switchTab(id, btn) {
  document.querySelectorAll('[role="tab"]').forEach(b =>
    b.setAttribute('aria-selected', 'false'));
  document.querySelectorAll('[role="tabpanel"]').forEach(p =>
    p.classList.remove('active'));

  btn.setAttribute('aria-selected', 'true');
  document.getElementById('tab-' + id).classList.add('active');
}

function switchTabById(id) {
  document.querySelectorAll('[role="tab"]').forEach(b => {
    b.setAttribute('aria-selected',
      String(b.getAttribute('aria-controls') === 'tab-' + id));
  });
  document.querySelectorAll('[role="tabpanel"]').forEach(p =>
    p.classList.toggle('active', p.id === 'tab-' + id));
}

function onTabKeydown(e) {
  const tabs = [...document.querySelectorAll('[role="tab"]')].filter(
    b => b.offsetParent !== null   /* skip hidden tabs */
  );
  const idx = tabs.indexOf(document.activeElement);
  if (idx === -1) return;

  const keys = { ArrowRight: 1, ArrowLeft: -1, Home: 0, End: tabs.length - 1 };
  if (!(e.key in keys)) return;

  e.preventDefault();
  const next = e.key === 'Home' ? 0
             : e.key === 'End'  ? tabs.length - 1
             : (idx + keys[e.key] + tabs.length) % tabs.length;

  tabs[next].focus();
  switchTab(tabs[next].getAttribute('aria-controls').replace('tab-', ''), tabs[next]);
}

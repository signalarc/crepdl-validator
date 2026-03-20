# CREPDL Validator — Java / Tomcat 10

ISO/IEC 19757-7:2020 Character Repertoire Validator  
A Jakarta EE 10 web application for Apache Tomcat 10.

---

## Project Structure

```
crepdl-validator/
├── pom.xml
└── src/main/
    ├── java/ie/crepdl/
    │   ├── CrepdlException.java     # Custom exception
    │   ├── CrepdlParser.java        # Parses CREPDL XML schema
    │   ├── CrepdlValidator.java     # Validates text against repertoire
    │   ├── IndexServlet.java        # Serves the HTML UI at /
    │   └── ValidateServlet.java     # REST endpoint POST /validate
    ├── webapp/
    │   └── WEB-INF/
    │       ├── web.xml              # Jakarta EE 10 deployment descriptor
    │       └── ui.html              # Single-page HTML/CSS/JS UI
    └── resources/                   # (empty, reserved for future use)
```

---

## Requirements

| Tool   | Version  |
|--------|----------|
| JDK    | 17+      |
| Maven  | 3.8+     |
| Tomcat | 10.1+    |

---

## Build

```bash
# From the project root (where pom.xml lives):
mvn clean package

# Output:
#   target/crepdl-validator.war
```

---

## Deploy to Tomcat 10

### Option 1 — Drop-in (auto-deploy)
```bash
cp target/crepdl-validator.war $CATALINA_HOME/webapps/
# Application will be available at:
#   http://localhost:8080/crepdl-validator/
```

### Option 2 — Tomcat Manager UI
1. Browse to `http://localhost:8080/manager/html`
2. Scroll to **WAR file to deploy**
3. Choose `target/crepdl-validator.war` → Deploy

### Option 3 — Root context (serve at /)
```bash
$CATALINA_HOME/bin/shutdown.sh
rm -rf $CATALINA_HOME/webapps/ROOT
cp target/crepdl-validator.war $CATALINA_HOME/webapps/ROOT.war
$CATALINA_HOME/bin/startup.sh
# Available at http://localhost:8080/
```

---

## REST API

### POST /validate

**Request** (`Content-Type: application/json`):
```json
{
  "schema": "<?xml version=\"1.0\"?><crepdl>...</crepdl>",
  "text":   "Text to validate against the repertoire"
}
```

**Response (success)**:
```json
{
  "ok": true,
  "repertoireName": "IrishGaeilge",
  "allowedCodePoints": 97,
  "totalCharacters": 312,
  "violationCount": 4,
  "violationRate": "1.28",
  "compliant": false,
  "warnings": [],
  "messages": {
    "en": "Character repertoire violation...",
    "ga": "Sarú tacar carachtar..."
  },
  "violations": [
    {
      "character": "é",
      "codePoint": 233,
      "hex": "U+00E9",
      "offset": 42,
      "unicodeName": "LATIN-1 SUPPLEMENT CHARACTER",
      "count": 2
    }
  ]
}
```

**Response (error)**:
```json
{ "ok": false, "error": "XML parse error: ..." }
```

---

## Supported CREPDL Elements

| Element                          | Description                          |
|----------------------------------|--------------------------------------|
| `<char cp="U+XXXX"/>`            | Single code point                    |
| `<range from="U+XXXX" to="U+YYYY"/>` | Inclusive range of code points   |
| `<union>…</union>`               | Transparent container (grouping)     |
| `<repertoire name="…"/>`         | Declares the repertoire name         |
| `<message xml:lang="…">…</message>` | Localised violation messages      |

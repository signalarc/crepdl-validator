# CREPDL Validator — Java / Tomcat 10

ISO/IEC 19757-7:2020 Character Repertoire Validator 

A web application for Apache Tomcat 10.

      Copyright 2026 Eamonn Neylon

      Licensed under the Apache License, Version 2.0 (the "License");
      you may not use this file except in compliance with the License.
      You may obtain a copy of the License at

          http://www.apache.org/licenses/LICENSE-2.0

      Unless required by applicable law or agreed to in writing, software
      distributed under the License is distributed on an "AS IS" BASIS,
      WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
      See the License for the specific language governing permissions and
      limitations under the License.


---

## Project Structure

```
crepdl-validator/
├── pom.xml
└── src/main/
    ├── java/ie/crepdl/
    │   ├── CrepdlException.java     # Custom exception
    │   ├── CrepdlParser.java        # Parses CREPDL XML schema (new + legacy formats)
    │   ├── CrepdlValidator.java     # Validates text against repertoire
    │   ├── IndexServlet.java        # Serves the HTML UI at /
    │   ├── StaticServlet.java       # Serves static assets at /static/*
    │   ├── TutorialServlet.java     # Serves the tutorial page at /tutorial
    │   └── ValidateServlet.java     # REST endpoint POST /validate
    ├── webapp/
    │   ├── WEB-INF/
    │   │   ├── web.xml              # Jakarta EE 10 deployment descriptor
    │   │   ├── ui.html              # Main application HTML template
    │   │   └── tutorial.html        # Tutorial and guide HTML template
    │   └── static/
    │       ├── css/app.css          # Application stylesheet
    │       └── js/app.js            # Application JavaScript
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

## URL Map

| URL            | Description                              |
|----------------|------------------------------------------|
| `/`            | Main validator application               |
| `/tutorial`    | Tutorial and guide                       |
| `/validate`    | REST API endpoint (POST)                 |
| `/static/*`    | Static assets (CSS, JS)                  |

---

## REST API

### POST /validate

**Request** (`Content-Type: application/json`):
```json
{
  "schema": "<?xml version=\"1.0\" encoding=\"UTF-8\"?><union xmlns=\"http://purl.oclc.org/dsdl/crepdl/ns/structure/2.0\"><char>U+0020-U+007E</char><char>U+00C0-U+00FF</char></union>",
  "text":   "Text to validate against the repertoire"
}
```

**Response (success)**:
```json
{
  "ok": true,
  "repertoireName": "union",
  "allowedCodePoints": 159,
  "totalCharacters": 312,
  "violationCount": 4,
  "violationRate": "1.28",
  "compliant": false,
  "warnings": [],
  "messages": {},
  "violations": [
    {
      "character": "日",
      "codePoint": 26085,
      "hex": "U+65E5",
      "offset": 42,
      "unicodeName": "CJK UNIFIED IDEOGRAPH",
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

## CREPDL Schema Format

Schemas must be well-formed XML in the CREPDL 2.0 namespace:

```
http://purl.oclc.org/dsdl/crepdl/ns/structure/2.0
```

The root element is a collection expression (typically `<union>`). There is no
outer wrapper — the collection element is the document root.

### Supported elements

| Element | Description |
|---------|-------------|
| `<char>U+XXXX</char>` | Single code point |
| `<char>U+XXXX-U+YYYY</char>` | Inclusive range of code points |
| `<union>…</union>` | Set union — permits code points in any child |
| `<intersection>…</intersection>` | Set intersection — permits only code points in all children |
| `<difference>…</difference>` | Set difference — first child minus subsequent children |
| `<ref href="other.crepdl"/>` | Reference to an external CREPDL file (parsed but not resolved — see note below) |

### Minimal example

```xml
<?xml version="1.0" encoding="UTF-8"?>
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
</union>
```

> **Note on `<ref>`:** External file references are valid CREPDL syntax but are not
> resolved by this validator. A warning is returned and the referenced characters
> are not included in the repertoire. Inline the contents of referenced files
> using `<union>` as a workaround.

### Legacy format

The parser also accepts schemas in the older `http://www.iso.org/ns/crepdl`
namespace, where code points are expressed as attributes rather than text content:

```xml
<crepdl xmlns="http://www.iso.org/ns/crepdl" version="2020">
  <repertoire name="Example" version="1.0">
    <union>
      <char cp="U+0041"/>
      <range from="U+0061" to="U+007A"/>
    </union>
  </repertoire>
</crepdl>
```

Both formats are detected automatically — no configuration required.

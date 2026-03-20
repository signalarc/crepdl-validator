package ie.crepdl;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Parses an ISO/IEC 19757-7:2020 CREPDL XML schema and extracts:
 * <ul>
 *   <li>The permitted character repertoire as a {@link Set} of Unicode code points</li>
 *   <li>The repertoire name declared in the {@code <repertoire>} element</li>
 *   <li>Validation messages from {@code <message>} elements (keyed by xml:lang)</li>
 *   <li>Any parse warnings</li>
 * </ul>
 *
 * Supported CREPDL elements:
 * <pre>
 *   &lt;char cp="U+XXXX"/&gt;
 *   &lt;range from="U+XXXX" to="U+YYYY"/&gt;
 *   &lt;union&gt; … &lt;/union&gt;   (transparent container)
 * </pre>
 */
public class CrepdlParser {

    // ── Result record ────────────────────────────────────────────────────────

    public static class ParseResult {
        /** Unicode code points that are permitted by this repertoire. */
        public final Set<Integer> allowedCodePoints;
        /** Value of the name attribute on &lt;repertoire&gt;, or "Unnamed". */
        public final String repertoireName;
        /** Messages from &lt;message xml:lang="…"&gt; elements. */
        public final Map<String, String> messages;
        /** Non-fatal warnings encountered during parsing. */
        public final List<String> warnings;

        public ParseResult(Set<Integer> allowedCodePoints,
                           String repertoireName,
                           Map<String, String> messages,
                           List<String> warnings) {
            this.allowedCodePoints = allowedCodePoints;
            this.repertoireName    = repertoireName;
            this.messages          = messages;
            this.warnings          = warnings;
        }
    }

    // ── Public API ───────────────────────────────────────────────────────────

    /**
     * Parse a CREPDL XML schema supplied as a string.
     *
     * @param xmlSource the full XML text of the CREPDL schema
     * @return a {@link ParseResult} containing the repertoire and metadata
     * @throws CrepdlException if the XML is malformed or structurally invalid
     */
    public ParseResult parse(String xmlSource) throws CrepdlException {
        if (xmlSource == null || xmlSource.isBlank()) {
            throw new CrepdlException("Schema source is empty.");
        }

        Document doc = parseXml(xmlSource);

        Set<Integer>         allowed  = new HashSet<>();
        Map<String, String>  messages = new LinkedHashMap<>();
        List<String>         warnings = new ArrayList<>();

        // ── Repertoire name ──────────────────────────────────────────────────
        String name = "Unnamed";
        NodeList repNodes = doc.getElementsByTagNameNS("*", "repertoire");
        if (repNodes.getLength() == 0) {
            // fall back to no-namespace lookup
            repNodes = doc.getElementsByTagName("repertoire");
        }
        if (repNodes.getLength() > 0) {
            Element repEl = (Element) repNodes.item(0);
            String attrName = repEl.getAttribute("name");
            if (attrName != null && !attrName.isBlank()) {
                name = attrName.trim();
            }
        }

        // ── <char cp="U+XXXX"/> ──────────────────────────────────────────────
        NodeList charNodes = doc.getElementsByTagNameNS("*", "char");
        if (charNodes.getLength() == 0) charNodes = doc.getElementsByTagName("char");
        for (int i = 0; i < charNodes.getLength(); i++) {
            Element el = (Element) charNodes.item(i);
            String cp = el.getAttribute("cp");
            if (cp == null || cp.isBlank()) {
                warnings.add("<char> element is missing a valid 'cp' attribute at index " + i);
                continue;
            }
            Integer codePoint = parseCodePoint(cp);
            if (codePoint == null) {
                warnings.add("<char> has unparseable cp value: '" + cp + "'");
            } else {
                allowed.add(codePoint);
            }
        }

        // ── <range from="U+XXXX" to="U+YYYY"/> ──────────────────────────────
        NodeList rangeNodes = doc.getElementsByTagNameNS("*", "range");
        if (rangeNodes.getLength() == 0) rangeNodes = doc.getElementsByTagName("range");
        for (int i = 0; i < rangeNodes.getLength(); i++) {
            Element el    = (Element) rangeNodes.item(i);
            String  sFrom = el.getAttribute("from");
            String  sTo   = el.getAttribute("to");
            Integer from  = parseCodePoint(sFrom);
            Integer to    = parseCodePoint(sTo);
            if (from == null || to == null) {
                warnings.add("<range> has invalid from/to: '" + sFrom + "' – '" + sTo + "'");
                continue;
            }
            if (from > to) {
                warnings.add("<range> from > to: '" + sFrom + "' – '" + sTo + "'");
                continue;
            }
            for (int cp = from; cp <= to; cp++) {
                allowed.add(cp);
            }
        }

        // ── <message xml:lang="…"> ───────────────────────────────────────────
        NodeList msgNodes = doc.getElementsByTagNameNS("*", "message");
        if (msgNodes.getLength() == 0) msgNodes = doc.getElementsByTagName("message");
        for (int i = 0; i < msgNodes.getLength(); i++) {
            Element el   = (Element) msgNodes.item(i);
            // xml:lang lives in the XML namespace
            String  lang = el.getAttributeNS("http://www.w3.org/XML/1998/namespace", "lang");
            if (lang == null || lang.isBlank()) lang = el.getAttribute("xml:lang");
            if (lang == null || lang.isBlank()) lang = "en";
            String text = el.getTextContent().trim();
            if (!text.isBlank()) {
                messages.put(lang, text);
            }
        }

        // ── Sanity check ─────────────────────────────────────────────────────
        if (allowed.isEmpty() && warnings.isEmpty()) {
            warnings.add("No <char> or <range> elements found. The repertoire is empty.");
        }

        return new ParseResult(allowed, name, messages, warnings);
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private Document parseXml(String source) throws CrepdlException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            // Disable external entity resolution for security
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(new InputSource(new StringReader(source)));
        } catch (ParserConfigurationException e) {
            throw new CrepdlException("XML parser configuration error: " + e.getMessage(), e);
        } catch (SAXException e) {
            throw new CrepdlException("XML parse error: " + e.getMessage(), e);
        } catch (IOException e) {
            throw new CrepdlException("IO error reading schema: " + e.getMessage(), e);
        }
    }

    /**
     * Parse a Unicode code point string such as {@code U+00E1} or {@code 00E1}.
     * Returns {@code null} if the value cannot be parsed.
     */
    static Integer parseCodePoint(String value) {
        if (value == null || value.isBlank()) return null;
        String s = value.trim().toUpperCase();
        if (s.startsWith("U+")) s = s.substring(2);
        try {
            int cp = Integer.parseInt(s, 16);
            return (cp >= 0 && cp <= Character.MAX_CODE_POINT) ? cp : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

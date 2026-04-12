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
 * Parses a CREPDL XML schema and extracts the permitted character repertoire
 * as a {@link Set} of Unicode code points.
 *
 * <p>Supports the new format (namespace
 * {@code http://purl.oclc.org/dsdl/crepdl/ns/structure/2.0}) where the root
 * element is a collection element and {@code <char>} carries its value as
 * text content:
 * <pre>
 *   &lt;union xmlns="http://purl.oclc.org/dsdl/crepdl/ns/structure/2.0"&gt;
 *     &lt;char&gt;U+0041&lt;/char&gt;
 *     &lt;char&gt;U+0061-U+007A&lt;/char&gt;
 *   &lt;/union&gt;
 * </pre>
 *
 * <p>Also supports the old format (namespace {@code http://www.iso.org/ns/crepdl})
 * where {@code <char>} uses a {@code cp} attribute and ranges use a separate
 * {@code <range>} element, so that existing schemas continue to work:
 * <pre>
 *   &lt;crepdl xmlns="http://www.iso.org/ns/crepdl" version="2020"&gt;
 *     &lt;repertoire name="English" version="1.0"&gt;
 *       &lt;union&gt;
 *         &lt;char cp="U+0041"/&gt;
 *         &lt;range from="U+0061" to="U+007A"/&gt;
 *       &lt;/union&gt;
 *     &lt;/repertoire&gt;
 *   &lt;/crepdl&gt;
 * </pre>
 */
public class CrepdlParser {

    private static final String NS_OLD = "http://www.iso.org/ns/crepdl";

    // ── Result record ────────────────────────────────────────────────────────

    public static class ParseResult {
        /** Unicode code points permitted by this repertoire. */
        public final Set<Integer> allowedCodePoints;
        /** Repertoire name, or a fallback if not declared. */
        public final String repertoireName;
        /** Validation messages keyed by xml:lang (old format only). */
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
     * Both the old (iso.org) and new (purl.oclc.org) formats are accepted.
     *
     * @param xmlSource the full XML text of the CREPDL schema
     * @return a {@link ParseResult} containing the repertoire and metadata
     * @throws CrepdlException if the XML is malformed or structurally invalid
     */
    public ParseResult parse(String xmlSource) throws CrepdlException {
        if (xmlSource == null || xmlSource.isBlank()) {
            throw new CrepdlException("Schema source is empty.");
        }

        Document doc  = parseXml(xmlSource);
        Element  root = doc.getDocumentElement();

        if (NS_OLD.equals(root.getNamespaceURI()) || "crepdl".equals(localName(root))) {
            return parseOldFormat(doc);
        } else {
            return parseNewFormat(root);
        }
    }

    // ── Old-format parser ────────────────────────────────────────────────────

    private ParseResult parseOldFormat(Document doc) {
        Set<Integer>        allowed  = new HashSet<>();
        Map<String, String> messages = new LinkedHashMap<>();
        List<String>        warnings = new ArrayList<>();

        // Repertoire name
        String name = "Unnamed";
        NodeList repNodes = doc.getElementsByTagNameNS("*", "repertoire");
        if (repNodes.getLength() == 0) repNodes = doc.getElementsByTagName("repertoire");
        if (repNodes.getLength() > 0) {
            String attrName = ((Element) repNodes.item(0)).getAttribute("name");
            if (attrName != null && !attrName.isBlank()) name = attrName.trim();
        }

        // <char cp="U+XXXX"/>
        NodeList charNodes = doc.getElementsByTagNameNS("*", "char");
        if (charNodes.getLength() == 0) charNodes = doc.getElementsByTagName("char");
        for (int i = 0; i < charNodes.getLength(); i++) {
            Element el = (Element) charNodes.item(i);
            String cp = el.getAttribute("cp");
            if (cp == null || cp.isBlank()) {
                warnings.add("<char> missing 'cp' attribute at index " + i);
                continue;
            }
            Integer codePoint = parseCodePoint(cp);
            if (codePoint == null) {
                warnings.add("<char> unparseable cp: '" + cp + "'");
            } else {
                allowed.add(codePoint);
            }
        }

        // <range from="U+XXXX" to="U+YYYY"/>
        NodeList rangeNodes = doc.getElementsByTagNameNS("*", "range");
        if (rangeNodes.getLength() == 0) rangeNodes = doc.getElementsByTagName("range");
        for (int i = 0; i < rangeNodes.getLength(); i++) {
            Element el   = (Element) rangeNodes.item(i);
            String sFrom = el.getAttribute("from");
            String sTo   = el.getAttribute("to");
            Integer from = parseCodePoint(sFrom);
            Integer to   = parseCodePoint(sTo);
            if (from == null || to == null) {
                warnings.add("<range> invalid from/to: '" + sFrom + "' - '" + sTo + "'");
                continue;
            }
            if (from > to) {
                warnings.add("<range> from > to: '" + sFrom + "' - '" + sTo + "'");
                continue;
            }
            for (int cp = from; cp <= to; cp++) allowed.add(cp);
        }

        // <message xml:lang="...">
        NodeList msgNodes = doc.getElementsByTagNameNS("*", "message");
        if (msgNodes.getLength() == 0) msgNodes = doc.getElementsByTagName("message");
        for (int i = 0; i < msgNodes.getLength(); i++) {
            Element el   = (Element) msgNodes.item(i);
            String  lang = el.getAttributeNS("http://www.w3.org/XML/1998/namespace", "lang");
            if (lang == null || lang.isBlank()) lang = el.getAttribute("xml:lang");
            if (lang == null || lang.isBlank()) lang = "en";
            String text = el.getTextContent().trim();
            if (!text.isBlank()) messages.put(lang, text);
        }

        if (allowed.isEmpty() && warnings.isEmpty()) {
            warnings.add("No <char> or <range> elements found. The repertoire is empty.");
        }

        return new ParseResult(allowed, name, messages, warnings);
    }

    // ── New-format parser ────────────────────────────────────────────────────

    private ParseResult parseNewFormat(Element root) {
        List<String>        warnings = new ArrayList<>();
        Map<String, String> messages = new LinkedHashMap<>();

        Set<Integer> allowed = evaluateColl(root, warnings);

        if (allowed.isEmpty() && warnings.isEmpty()) {
            warnings.add("No <char> elements found. The repertoire is empty.");
        }

        return new ParseResult(allowed, localName(root), messages, warnings);
    }

    // ── Recursive coll evaluator (new format) ────────────────────────────────

    private Set<Integer> evaluateColl(Element el, List<String> warnings) {
        switch (localName(el)) {
            case "union":        return evaluateUnion(el, warnings);
            case "intersection": return evaluateIntersection(el, warnings);
            case "difference":   return evaluateDifference(el, warnings);
            case "char":         return evaluateChar(el, warnings);
            case "ref":
                warnings.add("<ref href=\"" + el.getAttribute("href")
                        + "\"> external reference not supported; characters not included.");
                return new HashSet<>();
            case "repertoire":
                warnings.add("<repertoire registry=\"" + el.getAttribute("registry")
                        + "\"> registry lookup not supported; characters not included.");
                return new HashSet<>();
            default:
                warnings.add("Unknown CREPDL element <" + localName(el) + "> ignored.");
                return new HashSet<>();
        }
    }

    private Set<Integer> evaluateUnion(Element el, List<String> warnings) {
        Set<Integer> result = new HashSet<>();
        for (Element child : childElements(el)) result.addAll(evaluateColl(child, warnings));
        return result;
    }

    private Set<Integer> evaluateIntersection(Element el, List<String> warnings) {
        List<Element> children = childElements(el);
        if (children.isEmpty()) return new HashSet<>();
        Set<Integer> result = evaluateColl(children.get(0), warnings);
        for (int i = 1; i < children.size(); i++) result.retainAll(evaluateColl(children.get(i), warnings));
        return result;
    }

    private Set<Integer> evaluateDifference(Element el, List<String> warnings) {
        List<Element> children = childElements(el);
        if (children.isEmpty()) return new HashSet<>();
        Set<Integer> result = evaluateColl(children.get(0), warnings);
        for (int i = 1; i < children.size(); i++) result.removeAll(evaluateColl(children.get(i), warnings));
        return result;
    }

    /**
     * Evaluate a {@code <char>} element whose text content is one of:
     * <ul>
     *   <li>{@code U+XXXX}         — single code point</li>
     *   <li>{@code U+XXXX-U+YYYY}  — inclusive range</li>
     * </ul>
     */
    private Set<Integer> evaluateChar(Element el, List<String> warnings) {
        Set<Integer> result = new HashSet<>();

        String text = el.getTextContent().trim();
        if (text.isEmpty()) {
            warnings.add("<char> has empty text content; ignored.");
            return result;
        }

        // Range: U+XXXX-U+YYYY — split on the "-U+" separator
        int splitIdx = text.indexOf("-U+");
        if (splitIdx > 0 && text.toUpperCase().startsWith("U+")) {
            String fromStr = text.substring(0, splitIdx);
            String toStr   = text.substring(splitIdx + 1);   // skip the '-'
            Integer from = parseCodePoint(fromStr);
            Integer to   = parseCodePoint(toStr);
            if (from == null || to == null) {
                warnings.add("<char> range unparseable: '" + text + "'; ignored.");
                return result;
            }
            if (from > to) {
                warnings.add("<char> range start > end: '" + text + "'; ignored.");
                return result;
            }
            for (int cp = from; cp <= to; cp++) result.add(cp);
            return result;
        }

        // Single code point: U+XXXX
        Integer cp = parseCodePoint(text);
        if (cp == null) {
            warnings.add("<char> unparseable text: '" + text + "'; ignored.");
        } else {
            result.add(cp);
        }
        return result;
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private Document parseXml(String source) throws CrepdlException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(
                    "http://apache.org/xml/features/disallow-doctype-decl", true);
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

    private static String localName(Element el) {
        String ln = el.getLocalName();
        return (ln != null) ? ln : el.getTagName();
    }

    private static List<Element> childElements(Element parent) {
        List<Element> result = new ArrayList<>();
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element) result.add((Element) children.item(i));
        }
        return result;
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

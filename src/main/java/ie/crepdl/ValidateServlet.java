package ie.crepdl;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * REST endpoint: POST /validate
 *
 * Request JSON:
 * <pre>
 * {
 *   "schema": "&lt;?xml ...&gt;&lt;crepdl&gt;...&lt;/crepdl&gt;",
 *   "text":   "Text to validate"
 * }
 * </pre>
 *
 * Response JSON (success):
 * <pre>
 * {
 *   "ok": true,
 *   "repertoireName": "IrishGaeilge",
 *   "allowedCodePoints": 97,
 *   "totalCharacters": 312,
 *   "violationCount": 4,
 *   "violationRate": "1.28",
 *   "compliant": false,
 *   "warnings": [],
 *   "messages": { "en": "...", "ga": "..." },
 *   "violations": [
 *     { "character": "é", "codePoint": 233, "hex": "U+00E9",
 *       "offset": 42, "unicodeName": "LATIN-1 SUPPLEMENT CHARACTER",
 *       "count": 1 }
 *   ]
 * }
 * </pre>
 *
 * Response JSON (error):
 * <pre>
 * { "ok": false, "error": "XML parse error: ..." }
 * </pre>
 */
@WebServlet("/validate")
public class ValidateServlet extends HttpServlet {

    private static final Gson GSON = new Gson();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {

        resp.setContentType("application/json;charset=UTF-8");
        resp.setHeader("Cache-Control", "no-store");

        // ── Read request body ────────────────────────────────────────────────
        String body;
        try (BufferedReader reader = req.getReader()) {
            body = reader.lines().collect(Collectors.joining("\n"));
        }

        JsonObject requestJson;
        try {
            requestJson = GSON.fromJson(body, JsonObject.class);
        } catch (Exception e) {
            writeError(resp, HttpServletResponse.SC_BAD_REQUEST,
                       "Invalid JSON in request body.");
            return;
        }

        String schemaSource = jsonString(requestJson, "schema");
        String text         = jsonString(requestJson, "text");

        if (schemaSource == null || schemaSource.isBlank()) {
            writeError(resp, HttpServletResponse.SC_BAD_REQUEST,
                       "Missing 'schema' field in request.");
            return;
        }
        if (text == null) {
            text = "";
        }

        // ── Parse schema ─────────────────────────────────────────────────────
        CrepdlParser parser = new CrepdlParser();
        CrepdlParser.ParseResult parsed;
        try {
            parsed = parser.parse(schemaSource);
        } catch (CrepdlException e) {
            writeError(resp, 422,
                       e.getMessage());
            return;
        }

        // ── Validate text ─────────────────────────────────────────────────────
        CrepdlValidator validator = new CrepdlValidator();
        List<CrepdlValidator.Violation> violations =
                validator.validate(text, parsed.allowedCodePoints);

        // ── Aggregate violations by code point ───────────────────────────────
        Map<Integer, ViolationSummary> aggregated = new LinkedHashMap<>();
        for (CrepdlValidator.Violation v : violations) {
            aggregated.computeIfAbsent(v.codePoint,
                    k -> new ViolationSummary(v)).count++;
        }

        // ── Build response ────────────────────────────────────────────────────
        int    totalChars     = text.codePointCount(0, text.length());
        int    violationCount = violations.size();
        double rate           = totalChars > 0
                                ? (violationCount * 100.0 / totalChars)
                                : 0.0;

        JsonObject result = new JsonObject();
        result.addProperty("ok",                true);
        result.addProperty("repertoireName",    parsed.repertoireName);
        result.addProperty("allowedCodePoints", parsed.allowedCodePoints.size());
        result.addProperty("totalCharacters",   totalChars);
        result.addProperty("violationCount",    violationCount);
        result.addProperty("violationRate",     String.format("%.2f", rate));
        result.addProperty("compliant",         violations.isEmpty());

        // warnings array
        JsonArray warningsArr = new JsonArray();
        parsed.warnings.forEach(warningsArr::add);
        result.add("warnings", warningsArr);

        // messages object
        JsonObject messagesObj = new JsonObject();
        parsed.messages.forEach(messagesObj::addProperty);
        result.add("messages", messagesObj);

        // violations array (deduplicated, sorted by first occurrence)
        JsonArray violationsArr = new JsonArray();
        for (ViolationSummary s : aggregated.values()) {
            JsonObject vo = new JsonObject();
            vo.addProperty("character",   s.violation.character);
            vo.addProperty("codePoint",   s.violation.codePoint);
            vo.addProperty("hex",         s.violation.hex);
            vo.addProperty("offset",      s.violation.offset);
            vo.addProperty("unicodeName", s.violation.unicodeName);
            vo.addProperty("count",       s.count);
            violationsArr.add(vo);
        }
        result.add("violations", violationsArr);

        resp.setStatus(HttpServletResponse.SC_OK);
        try (PrintWriter out = resp.getWriter()) {
            out.print(GSON.toJson(result));
        }
    }

    @Override
    protected void doOptions(HttpServletRequest req, HttpServletResponse resp) {
        resp.setHeader("Allow", "POST, OPTIONS");
        resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void writeError(HttpServletResponse resp, int status, String message)
            throws IOException {
        resp.setStatus(status);
        JsonObject err = new JsonObject();
        err.addProperty("ok",    false);
        err.addProperty("error", message);
        try (PrintWriter out = resp.getWriter()) {
            out.print(GSON.toJson(err));
        }
    }

    private String jsonString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) return null;
        return obj.get(key).getAsString();
    }

    // ── Inner helper ──────────────────────────────────────────────────────────

    private static class ViolationSummary {
        final CrepdlValidator.Violation violation;
        int count = 0;
        ViolationSummary(CrepdlValidator.Violation v) { this.violation = v; }
    }
}

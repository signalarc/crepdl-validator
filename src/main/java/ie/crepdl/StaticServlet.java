package ie.crepdl;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Serves static assets (CSS, JS) from /static/ in the webapp root.
 * Mapped to /static/* so Tomcat's default servlet is not relied upon.
 *
 * Files are read directly from the servlet context — they sit under
 * src/main/webapp/static/ and are packaged into the WAR as /static/*.
 */
@WebServlet(urlPatterns = "/static/*")
public class StaticServlet extends HttpServlet {

    private static final Map<String, String> MIME_TYPES = new HashMap<>();

    static {
        MIME_TYPES.put("css",  "text/css; charset=UTF-8");
        MIME_TYPES.put("js",   "application/javascript; charset=UTF-8");
        MIME_TYPES.put("html", "text/html; charset=UTF-8");
        MIME_TYPES.put("ico",  "image/x-icon");
        MIME_TYPES.put("png",  "image/png");
        MIME_TYPES.put("svg",  "image/svg+xml");
        MIME_TYPES.put("woff2","font/woff2");
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {

        // pathInfo is e.g. "/css/app.css" or "/js/app.js"
        String pathInfo = req.getPathInfo();
        if (pathInfo == null || pathInfo.equals("/")) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        // Prevent directory traversal
        if (pathInfo.contains("..")) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        String resourcePath = "/static" + pathInfo;

        try (InputStream is = getServletContext().getResourceAsStream(resourcePath)) {
            if (is == null) {
                resp.sendError(HttpServletResponse.SC_NOT_FOUND, resourcePath);
                return;
            }

            // Determine MIME type from file extension
            String ext = "";
            int dot = pathInfo.lastIndexOf('.');
            if (dot >= 0) {
                ext = pathInfo.substring(dot + 1).toLowerCase();
            }
            String mimeType = MIME_TYPES.getOrDefault(ext, "application/octet-stream");

            resp.setContentType(mimeType);
            resp.setHeader("Cache-Control", "max-age=3600");

            try (OutputStream out = resp.getOutputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = is.read(buf)) != -1) {
                    out.write(buf, 0, n);
                }
            }
        }
    }
}

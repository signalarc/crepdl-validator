package ie.crepdl;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

/**
 * Serves the single-page HTML application at the context root (/).
 * The HTML is loaded from {@code /WEB-INF/ui.html} at runtime so it
 * can be updated without recompiling the Java code.
 */
@WebServlet(urlPatterns = {"", "/"})
public class IndexServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {

        resp.setContentType("text/html;charset=UTF-8");
        resp.setHeader("Cache-Control", "no-store");

        // Load the HTML template from WEB-INF (not directly web-accessible)
        try (InputStream is = getServletContext()
                .getResourceAsStream("/WEB-INF/ui.html")) {

            if (is == null) {
                resp.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                               "UI template not found: /WEB-INF/ui.html");
                return;
            }

            String html = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            try (PrintWriter out = resp.getWriter()) {
                out.print(html);
            }
        }
    }
}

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
 * Serves the tutorial and guide page at /tutorial.
 * The HTML is loaded from {@code /WEB-INF/tutorial.html} at runtime.
 */
@WebServlet(urlPatterns = "/tutorial")
public class TutorialServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {

        resp.setContentType("text/html;charset=UTF-8");
        resp.setHeader("Cache-Control", "no-store");

        try (InputStream is = getServletContext()
                .getResourceAsStream("/WEB-INF/tutorial.html")) {

            if (is == null) {
                resp.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                               "Tutorial template not found: /WEB-INF/tutorial.html");
                return;
            }

            String html = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            try (PrintWriter out = resp.getWriter()) {
                out.print(html);
            }
        }
    }
}

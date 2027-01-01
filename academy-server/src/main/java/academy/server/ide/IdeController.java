package academy.server.ide;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.List;

/**
 * {@code POST /api/ide/open} opens a course file at a line in an IDE; {@code GET /api/ide/found} lists the IDEs found
 * now. Opening is POST only: the localhost guard lets a GET through with no Origin, and a hostile page can make a
 * browser send one, while a POST needs Kalinka's own Origin and client header.
 */
@RestController
class IdeController {

    private final IdeOpener opener;
    private final IdeFinder finder;

    IdeController(IdeOpener opener, IdeFinder finder) {
        this.opener = opener;
        this.finder = finder;
    }

    @PostMapping("/api/ide/open")
    OpenAnswer open(@RequestBody JsonNode body) {
        return opener.open(OpenRequest.from(body));
    }

    @GetMapping("/api/ide/found")
    List<FoundAnswer> found() {
        return finder.found().stream().map(FoundAnswer::of).toList();
    }
}

package academy.server.card;

import academy.server.catalog.LessonCatalog;
import academy.server.ingest.Ingestor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /api/skill-card}: the card, from the latest read-model snapshot. It only reads; nothing is signed. */
@RestController
public class SkillCardController {

    private final Ingestor ingestor;
    private final LessonCatalog catalog;

    public SkillCardController(Ingestor ingestor, LessonCatalog catalog) {
        this.ingestor = ingestor;
        this.catalog = catalog;
    }

    /** The skill card for the clone's lessons, from each attempted item's evidence. */
    @GetMapping("/api/skill-card")
    public SkillCard skillCard() {
        return SkillCard.from(catalog, ingestor.evidence(), ingestor.progress().devProfile());
    }
}

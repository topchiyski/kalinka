package academy.server.page;

import academy.server.catalog.Lesson;
import academy.server.catalog.LessonCatalog;
import academy.server.clip.ClipDownload;
import academy.server.ide.IdeOpener;
import academy.server.ide.OpenAnswer;
import academy.server.ide.OpenRequest;
import academy.server.ingest.Ingestor;
import academy.server.page.LessonPageModel.ExerciseOnPage;
import academy.server.page.MenuEntry.Page;
import academy.server.progress.ProgressView;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

/**
 * The server-built pages. Each page is rendered from models built in Java from the latest progress snapshot. The
 * controller touches no file, and its one request that does more than read asks the IDE opener to open an exercise's
 * test file, at the place the exercise locator found and never one the browser names.
 */
@Controller
class PageController {

    private final Ingestor ingestor;
    private final LessonCatalog catalog;
    private final ExerciseLocator locator;
    private final IdeOpener opener;
    private final SystemName system;
    private final LessonClips clips;
    private final ClipDownload download;

    PageController(Ingestor ingestor, LessonCatalog catalog, ExerciseLocator locator, IdeOpener opener,
                   SystemName system, LessonClips clips, ClipDownload download) {
        this.ingestor = ingestor;
        this.catalog = catalog;
        this.locator = locator;
        this.opener = opener;
        this.system = system;
        this.clips = clips;
        this.download = download;
    }

    /** Today, which is also the page at the start address: the header, and the place the next exercise loads into. */
    @GetMapping({"/", "/today"})
    String today(Model model) {
        model.addAttribute("header", HeaderModelBuilder.build(Page.TODAY, ingestor.progress().devProfile()));
        model.addAttribute("videos", VideosModelBuilder.onToday(download.state()));
        return "today";
    }

    /** Today's next exercise alone, which the page loads and loads again whenever progress changes. */
    @GetMapping("/today/next-item")
    String nextItem(Model model) {
        model.addAttribute("nextItem", NextItemModelBuilder.build(catalog.lessons(), ingestor.progress().items()));
        return "fragments/next-item :: next-item";
    }

    /** Lessons: the header, and the place the list of lessons loads into. */
    @GetMapping("/lessons")
    String lessons(Model model) {
        model.addAttribute("header", HeaderModelBuilder.build(Page.LESSONS, ingestor.progress().devProfile()));
        model.addAttribute("videos", VideosModelBuilder.onLessons(download.state()));
        return "lessons";
    }

    /** The list of lessons alone, which the page loads and loads again whenever progress changes. */
    @GetMapping("/lessons/list")
    String lessonsList(Model model) {
        ProgressView progress = ingestor.progress();
        model.addAttribute("lessons",
                LessonsModelBuilder.build(catalog.lessons(), progress.items(), progress.courses()));
        return "fragments/lessons-list :: lessons-list";
    }

    /** A lesson page: its title and claim, its clips, the prediction pointer, and where to write each test. */
    @GetMapping("/lessons/{course}/{lesson}")
    String lesson(@PathVariable String course, @PathVariable String lesson, Model model) {
        Lesson found = lessonAt(course, lesson);
        model.addAttribute("header", HeaderModelBuilder.build(Page.LESSONS, ingestor.progress().devProfile()));
        model.addAttribute("lesson", page(found));
        model.addAttribute("clips", clips.of(found));
        model.addAttribute("videos", VideosModelBuilder.onLessons(download.state()));
        model.addAttribute("lessonAddress", LessonsModelBuilder.address(found));
        model.addAttribute("goToFileKeys", OpenOutcomeModelBuilder.goToFileKeys(system));
        return "lesson";
    }

    /** Results: the header, and the place the last runs load into. */
    @GetMapping("/results")
    String results(Model model) {
        model.addAttribute("header", HeaderModelBuilder.build(Page.RESULTS, ingestor.progress().devProfile()));
        return "results";
    }

    /** The last runs alone, which the page loads and loads again whenever progress changes. */
    @GetMapping("/results/list")
    String resultsList(Model model) {
        model.addAttribute("results", ResultsModelBuilder.build(catalog.lessons(), ingestor.progress().items()));
        return "fragments/results-list :: results-list";
    }

    /** Opens the test file of a lesson's exercise in the IDE, and answers with what the lesson page adds. */
    @PostMapping("/lessons/{course}/{lesson}/exercises/{number}/open")
    String open(@PathVariable String course, @PathVariable String lesson, @PathVariable String number, Model model) {
        Lesson found = lessonAt(course, lesson);
        // Compared as text, so 01 or a word is an address of no exercise and not a number to read.
        ExerciseOnPage exercise = page(found).exercises().stream()
                .filter(candidate -> String.valueOf(candidate.exercise().number()).equals(number))
                .findFirst()
                .orElseThrow(PageController::notFound);
        model.addAttribute("outcome", exercise.place().map(place -> open(found, place))
                .orElseGet(OpenOutcomeModelBuilder::noPlace));
        return "fragments/open-outcome :: open-outcome";
    }

    private OpenOutcomeModel open(Lesson lesson, ExercisePlace place) {
        OpenAnswer answer = opener.open(
                new OpenRequest(lesson.course(), place.path(), place.line(), Optional.empty()));
        return OpenOutcomeModelBuilder.build(answer, place, system);
    }

    private LessonPageModel page(Lesson lesson) {
        return LessonPageModelBuilder.build(lesson, ingestor.progress().items(), locator.places(lesson));
    }

    private Lesson lessonAt(String course, String lesson) {
        String address = "/lessons/" + course + "/" + lesson;
        return catalog.lessons().stream()
                .filter(candidate -> LessonsModelBuilder.address(candidate).equals(address))
                .findFirst()
                .orElseThrow(PageController::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}

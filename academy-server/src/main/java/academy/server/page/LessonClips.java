package academy.server.page;

import academy.server.catalog.Lesson;
import academy.server.clip.ClipFolder;
import academy.server.clip.ClipList;
import org.springframework.stereotype.Component;

import java.util.List;

/** The clips a lesson page shows: those the clip list names whose video is ready on this computer, and no others. */
@Component
class LessonClips {

    private final ClipList clips;
    private final ClipFolder folder;

    LessonClips(ClipList clips, ClipFolder folder) {
        this.clips = clips;
        this.folder = folder;
    }

    /** The clips of {@code lesson} that can play now, in the order of its steps; empty when there is none. */
    List<ClipOnPage> of(Lesson lesson) {
        return clips.of(lesson).stream().filter(clip -> folder.video(clip).isPresent()).map(ClipOnPage::of).toList();
    }
}

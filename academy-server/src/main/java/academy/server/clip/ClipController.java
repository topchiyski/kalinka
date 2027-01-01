package academy.server.clip;

import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * The video and the captions of a clip, for the lesson page that plays it. An address is only compared with the ones of
 * the listed clips and never becomes a path, so nothing else on the computer can be asked for here.
 */
@RestController
class ClipController {

    private static final MediaType VIDEO = new MediaType("video", "mp4");
    private static final MediaType CAPTIONS = new MediaType("text", "vtt", StandardCharsets.UTF_8);

    private final ClipList clips;
    private final ClipFolder folder;

    ClipController(ClipList clips, ClipFolder folder) {
        this.clips = clips;
        this.folder = folder;
    }

    /** A clip's video, whole or the part the browser asks for; 404 when no clip that can play has the address. */
    @GetMapping("/clips/{course}/{name}.mp4")
    ResponseEntity<Resource> video(@PathVariable String course, @PathVariable String name) {
        String address = "/clips/" + course + "/" + name + ".mp4";
        return clips.clips().stream().filter(clip -> clip.videoAddress().equals(address)).findFirst()
                .flatMap(folder::video)
                .map(video -> ResponseEntity.ok().contentType(VIDEO).body(video))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** The captions of a clip, as the list's own folder holds them; 404 for a name no listed clip has. */
    @GetMapping("/clips/{course}/{name}.vtt")
    ResponseEntity<String> captions(@PathVariable String course, @PathVariable String name) {
        String address = "/clips/" + course + "/" + name + ".vtt";
        return clips.clips().stream().filter(clip -> clip.captionsAddress().equals(address)).findFirst()
                .map(clip -> ResponseEntity.ok().contentType(CAPTIONS).body(clip.captions().text()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}

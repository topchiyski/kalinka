package academy.server.page;

import academy.server.clip.ClipDownload;
import academy.server.clip.DownloadState;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * The part of a page about the course videos: the learner's answer, and how far the download is. No request names a
 * video or an address: the clip list alone says what is fetched.
 */
@Controller
class VideosController {

    private static final String VIDEOS = "fragments/videos :: videos";

    private final ClipDownload download;

    VideosController(ClipDownload download) {
        this.download = download;
    }

    /** The learner pressed the button: with the box ticked the download starts, without it nothing is fetched. */
    @PostMapping("/videos")
    String answer(@RequestParam(defaultValue = "false") boolean wanted, Model model) {
        download.answer(wanted);
        model.addAttribute("videos", VideosModelBuilder.afterAnAnswer(download.state()));
        return VIDEOS;
    }

    /** How far the download is; no content while the page that shows {@code here} videos is still right. */
    @GetMapping("/videos/progress")
    String progress(@RequestParam int here, Model model, HttpServletResponse response) {
        DownloadState state = download.state();
        if (VideosModelBuilder.isUnchanged(state, here)) {
            response.setStatus(HttpServletResponse.SC_NO_CONTENT);
        }
        model.addAttribute("videos", VideosModelBuilder.afterAnAnswer(state));
        return VIDEOS;
    }
}

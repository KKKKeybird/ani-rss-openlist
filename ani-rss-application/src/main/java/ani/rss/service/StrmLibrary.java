package ani.rss.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

/** Read-only view of the STRM files published for cloud media. */
@Component
public class StrmLibrary {
    private final Path root;
    private final Path cloudPrefix;
    private final URI openListOrigin;

    public StrmLibrary(@Value("${ani-rss.strm-root:}") String root,
                       @Value("${ani-rss.strm-cloud-prefix:/115}") String cloudPrefix,
                       @Value("${ani-rss.strm-openlist-origin:}") String openListOrigin) {
        this.root = root.isBlank() ? null : Path.of(root).toAbsolutePath().normalize();
        this.cloudPrefix = Path.of(cloudPrefix).toAbsolutePath().normalize();
        this.openListOrigin = openListOrigin.isBlank() ? null : URI.create(openListOrigin);
    }

    public Optional<File> directory(String cloudPath) {
        if (root == null) {
            return Optional.empty();
        }
        Path path = Path.of(cloudPath).normalize();
        if (path.equals(cloudPrefix) || !path.startsWith(cloudPrefix)) {
            return Optional.empty();
        }
        Path directory = root.resolve(cloudPrefix.relativize(path));
        // The shared library is an input. Never follow a link outside its tree.
        for (Path parent = directory; !parent.equals(root); parent = parent.getParent()) {
            if (Files.isSymbolicLink(parent)) {
                return Optional.empty();
            }
        }
        return Optional.of(directory.toFile());
    }

    public boolean isMapped(String path) {
        return directory(path).isPresent();
    }

    public URI browserUrl(URI stream) {
        if (openListOrigin == null
                || !stream.getScheme().equalsIgnoreCase(openListOrigin.getScheme())
                || !stream.getRawAuthority().equalsIgnoreCase(openListOrigin.getRawAuthority())
                || !stream.getRawPath().startsWith("/d/")
                || stream.getRawQuery() == null) {
            return stream;
        }
        return URI.create(stream.getScheme() + "://" + stream.getRawAuthority()
                + "/p/" + stream.getRawPath().substring(3)
                + "?" + stream.getRawQuery() + "&force=1");
    }

    public static boolean isStrm(File file) {
        return file.getName().toLowerCase(Locale.ROOT).endsWith(".strm");
    }

    public static Optional<URI> streamUrl(File file) {
        Path path = file.toPath();
        if (!isStrm(file) || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            return Optional.empty();
        }
        try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = input.readNBytes(8193);
            if (bytes.length > 8192) {
                return Optional.empty();
            }
            String text = new String(bytes, java.nio.charset.StandardCharsets.UTF_8)
                    .replaceFirst("^\uFEFF", "").strip();
            URI url = URI.create(text);
            if (!("http".equalsIgnoreCase(url.getScheme()) || "https".equalsIgnoreCase(url.getScheme()))
                    || url.getHost() == null || url.getUserInfo() != null) {
                return Optional.empty();
            }
            return Optional.of(url);
        } catch (IOException | IllegalArgumentException ignored) {
            return Optional.empty();
        }
    }
}

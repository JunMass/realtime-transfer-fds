import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.module.blackbird.BlackbirdModule;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.util.Jetty;
import org.eclipse.jetty.ee10.servlet.ServletContextHandler;
import org.jline.reader.LineReader;
import org.slf4j.LoggerFactory;
import org.xerial.snappy.Snappy;
import com.github.luben.zstd.Zstd;
import net.jpountz.lz4.LZ4Factory;
import java.util.Arrays;
import java.util.Collections;

class Kafka4DependencySmoke {
    public static void main(String[] args) throws Exception {
        var mapper = new ObjectMapper().registerModule(new BlackbirdModule());
        if (!mapper.readTree("{\"ok\":true}").get("ok").asBoolean())
            throw new AssertionError("Jackson JSON");
        if (!new ObjectMapper(new YAMLFactory()).readTree("ok: true").get("ok").asBoolean())
            throw new AssertionError("Jackson YAML");
        if (!Jetty.VERSION.equals("12.0.38")) throw new AssertionError("Jetty version");
        new ServletContextHandler().destroy();
        new Server().destroy(); // Never starts a listener or broker.
        Class.forName(LineReader.class.getName());
        if (!LoggerFactory.getILoggerFactory().getClass().getName().contains("Log4jLoggerFactory"))
            throw new AssertionError("SLF4J Log4j2 binding");
        if (Collections.list(Kafka4DependencySmoke.class.getClassLoader()
                .getResources("META-INF/services/org.slf4j.spi.SLF4JServiceProvider")).size() != 1)
            throw new AssertionError("Multiple SLF4J providers");
        if (!Collections.list(Kafka4DependencySmoke.class.getClassLoader()
                .getResources("org/slf4j/impl/StaticLoggerBinder.class")).isEmpty())
            throw new AssertionError("Legacy SLF4J binding remains");
        byte[] input = "offline-kafka4-compression-check".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (!Arrays.equals(input, Snappy.uncompress(Snappy.compress(input))))
            throw new AssertionError("Snappy native round trip");
        if (!Arrays.equals(input, Zstd.decompress(Zstd.compress(input), input.length)))
            throw new AssertionError("Zstd native round trip");
        var lz4Properties = new java.util.Properties();
        try (var inputStream = Kafka4DependencySmoke.class.getClassLoader().getResourceAsStream(
                "META-INF/maven/at.yawk.lz4/lz4-java/pom.properties")) {
            if (inputStream == null) throw new AssertionError("LZ4 Maven identity missing");
            lz4Properties.load(inputStream);
        }
        if (!"1.11.4".equals(lz4Properties.getProperty("version")))
            throw new AssertionError("LZ4 patched version");
        if (Collections.list(Kafka4DependencySmoke.class.getClassLoader()
                .getResources("net/jpountz/lz4/LZ4Factory.class")).size() != 1)
            throw new AssertionError("Multiple LZ4 artifacts");
        // Do not silently fall back to Java: exercise the patched native loader.
        var lz4 = LZ4Factory.nativeInstance();
        byte[] compressed = lz4.fastCompressor().compress(input);
        byte[] restored = lz4.safeDecompressor().decompress(compressed, input.length);
        if (!Arrays.equals(input, restored)) throw new AssertionError("LZ4 round trip");
        System.out.println("KAFKA4_DEPENDENCY_SMOKE_OK");
    }
}

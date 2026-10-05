import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.module.scala.DefaultScalaModule;
import io.netty.buffer.Unpooled;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.SslProvider;
import org.eclipse.jetty.server.Server;
import org.jline.reader.LineReader;
import org.apache.zookeeper.Version;
import org.codehaus.plexus.util.StringUtils;
import org.slf4j.LoggerFactory;

class KafkaDependencySmoke {
    public static void main(String[] args) throws Exception {
        var mapper = new ObjectMapper().registerModule(new DefaultScalaModule());
        if (mapper.readTree("{\"ok\":true}").get("ok").asBoolean() != true)
            throw new AssertionError("Jackson round trip");
        var buffer = Unpooled.buffer(8);
        buffer.writeLong(42L);
        if (buffer.readLong() != 42L) throw new AssertionError("Netty buffer");
        buffer.release();
        SslContextBuilder.forClient().sslProvider(SslProvider.JDK).build();
        new Server().destroy(); // No listener or network binding.
        Class.forName(LineReader.class.getName());
        if (!Version.getVersion().startsWith("3.8.6")) throw new AssertionError("ZooKeeper version");
        if (!StringUtils.isNotEmpty("ok")) throw new AssertionError("Plexus");
        if (!LoggerFactory.getILoggerFactory().getClass().getName().contains("Reload4j"))
            throw new AssertionError("SLF4J binding");
        if (java.util.Collections.list(KafkaDependencySmoke.class.getClassLoader()
                .getResources("META-INF/services/org.slf4j.spi.SLF4JServiceProvider")).size() != 1)
            throw new AssertionError("Multiple SLF4J providers");
        System.out.println("KAFKA_DEPENDENCY_SMOKE_OK");
    }
}

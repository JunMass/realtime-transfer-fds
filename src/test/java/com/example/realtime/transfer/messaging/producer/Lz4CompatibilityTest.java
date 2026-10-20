package com.example.realtime.transfer.messaging.producer;

import net.jpountz.lz4.LZ4Factory;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class Lz4CompatibilityTest {

    @Test
    void usesSinglePatchedLz4Artifact() throws Exception {
        var loader = LZ4Factory.class.getClassLoader();
        assertThat(Collections.list(loader.getResources("net/jpountz/lz4/LZ4Factory.class")))
                .hasSize(1);
        var properties = new Properties();
        try (var input = loader.getResourceAsStream("META-INF/maven/at.yawk.lz4/lz4-java/pom.properties")) {
            assertThat(input).isNotNull();
            properties.load(input);
        }
        assertThat(properties.getProperty("version")).isEqualTo("1.11.4");
    }

    @Test
    void nativeAndJavaImplementationsCanReadEachOthersCompressedBytes() {
        byte[] input = "patched-lz4-kafka-compatibility-check".repeat(32)
                .getBytes(StandardCharsets.UTF_8);
        var nativeLz4 = LZ4Factory.nativeInstance();
        var javaLz4 = LZ4Factory.safeInstance();

        assertThat(javaLz4.safeDecompressor().decompress(
                nativeLz4.fastCompressor().compress(input), input.length)).isEqualTo(input);
        assertThat(nativeLz4.safeDecompressor().decompress(
                javaLz4.fastCompressor().compress(input), input.length)).isEqualTo(input);
    }
}

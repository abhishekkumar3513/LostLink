package com.lostlink.item;

import static org.junit.jupiter.api.Assertions.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class ImageCodecTest {
    @Test
    void decodesAndReencodesWithoutTrailingPayload() throws Exception {
        var output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2000,500,BufferedImage.TYPE_INT_RGB),"png",output);
        output.write("private trailing data".getBytes());
        var clean = ImageCodec.sanitize(new MockMultipartFile("image","test.png","image/png",output.toByteArray()));
        var image = ImageIO.read(new ByteArrayInputStream(clean));
        assertEquals(1600,image.getWidth());
        assertEquals(400,image.getHeight());
        assertFalse(new String(clean,java.nio.charset.StandardCharsets.ISO_8859_1).contains("private trailing data"));
    }

    @Test
    void blocksOversizedAndDisguisedFiles() {
        assertEquals(413,assertThrows(ResponseStatusException.class, () -> ImageCodec.sanitize(
                new MockMultipartFile("image","a.jpg","image/jpeg",new byte[5242881]))).getStatusCode().value());
        assertEquals(415,assertThrows(ResponseStatusException.class, () -> ImageCodec.sanitize(
                new MockMultipartFile("image","photo.png","image/png","<svg/>".getBytes()))).getStatusCode().value());
    }
}

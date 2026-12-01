package com.tracebox.inventory.qrcode;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.tracebox.inventory.config.QrProperties;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;

import static org.assertj.core.api.Assertions.assertThat;

class QrImageGeneratorTest {

    @Test
    void generatedPng_decodesBackToTheExactToken() throws Exception {
        byte[] png = new QrImageGenerator(new QrProperties("QR-", 300)).generatePng("QR-8F7A92BC1D3E5A07");

        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        assertThat(image.getWidth()).isEqualTo(300);
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)));
        assertThat(new MultiFormatReader().decode(bitmap).getText()).isEqualTo("QR-8F7A92BC1D3E5A07");
    }
}

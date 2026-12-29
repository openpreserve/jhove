package edu.harvard.hul.ois.jhove.module;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;

import org.junit.Test;

import edu.harvard.hul.ois.jhove.JhoveBase;
import edu.harvard.hul.ois.jhove.RepInfo;

public class AiffModuleTest {
    /** Mono, 8-bit silence at 44100 Hz, with a pad byte for an odd sample count. */
    private static byte[] aiff(int samples) {
        ByteBuffer file = ByteBuffer.allocate(54 + samples + (samples & 1));
        file.put("FORM".getBytes(US_ASCII)).putInt(file.capacity() - 8);
        file.put("AIFFCOMM".getBytes(US_ASCII)).putInt(18);
        file.putShort((short) 1).putInt(samples).putShort((short) 8);
        file.putShort((short) 0x400E).putLong(0xAC44000000000000L);
        file.put("SSND".getBytes(US_ASCII)).putInt(8 + samples);
        file.putInt(0).putInt(0); // offset and block size
        return file.array();
    }

    private static RepInfo parse(InputStream stream) throws Exception {
        AiffModule module = new AiffModule();
        module.setBase(new JhoveBase());
        RepInfo info = new RepInfo("silence.aiff");
        module.parse(stream, info, 0);
        return info;
    }

    private static void assertTruncated(byte[] file, int missing) throws Exception {
        int length = file.length - missing;
        RepInfo info = parse(new ByteArrayInputStream(file, 0, length));
        assertEquals(RepInfo.FALSE, info.getWellFormed());
        assertTrue(info.getMessage().stream().anyMatch(message ->
                "AIFF-HUL-8".equals(message.getId()) && message.getOffset() == length));
    }

    @Test
    public void truncatedSoundData() throws Exception {
        byte[] file = aiff(4);
        assertEquals(RepInfo.TRUE, parse(new ByteArrayInputStream(file)).getValid());
        assertTruncated(file, 1);
        assertTruncated(file, 4);
    }

    @Test
    public void oddSoundDataRequiresPadding() throws Exception {
        byte[] file = aiff(3);
        assertEquals(RepInfo.TRUE, parse(new ByteArrayInputStream(file)).getValid());
        assertTruncated(file, 1);
    }

    @Test
    public void truncatedFinalMetadata() throws Exception {
        for (String id : new String[] { "ANNO", "JUNK" }) {
            byte[] sound = aiff(4);
            ByteBuffer file = ByteBuffer.allocate(sound.length + 12);
            file.put(sound).putInt(4, file.capacity() - 8);
            file.put(id.getBytes(US_ASCII)).putInt(4).put("Test".getBytes(US_ASCII));
            assertEquals(RepInfo.TRUE, parse(new ByteArrayInputStream(file.array())).getValid());
            assertTruncated(file.array(), 2);
        }
    }

    @Test
    public void noBytesAvailableDoesNotMeanEndOfFile() throws Exception {
        InputStream stream = new ByteArrayInputStream(aiff(16384)) {
            @Override
            public int available() {
                return 0;
            }
        };
        assertEquals(RepInfo.TRUE, parse(stream).getValid());
        assertEquals(-1, stream.read());
    }
}

package com.aston.alitheme.pack;

import org.junit.Test;
import java.io.File;
import java.io.RandomAccessFile;
import java.util.zip.ZipFile;
import java.util.zip.ZipEntry;
import static org.junit.Assert.*;

public class ApkZipTest
{
    @Test
    public void storesEntriesAndAlignsResourceTable() throws Exception
    {
        File file = File.createTempFile("iconomorph-", ".apk");
        byte[] payload = {1, 2, 3, 4, 5};
        try
        {
            ApkZip zip = new ApkZip();
            zip.put("a", new byte[]{42});
            zip.put("resources.arsc", payload);
            zip.write(file);
            try (ZipFile reader = new ZipFile(file))
            {
                ZipEntry entry = reader.getEntry("resources.arsc");
                assertNotNull(entry);
                assertEquals(ZipEntry.STORED, entry.getMethod());
                byte[] actual = new byte[payload.length];
                try (java.io.DataInputStream input = new java.io.DataInputStream(reader.getInputStream(entry)))
                {
                    input.readFully(actual);
                    assertEquals(-1, input.read());
                }
                assertArrayEquals(payload, actual);
            }
            try (RandomAccessFile reader = new RandomAccessFile(file, "r"))
            {
                for (int i = 0; i < 2; i++)
                {
                    long start = reader.getFilePointer();
                    assertEquals(0x04034b50, Integer.reverseBytes(reader.readInt()));
                    reader.seek(start + 18);
                    long size = Integer.toUnsignedLong(Integer.reverseBytes(reader.readInt()));
                    reader.seek(start + 26);
                    int nameLength = Short.toUnsignedInt(Short.reverseBytes(reader.readShort()));
                    int extraLength = Short.toUnsignedInt(Short.reverseBytes(reader.readShort()));
                    long dataOffset = start + 30 + nameLength + extraLength;
                    assertEquals(0, dataOffset % 4);
                    reader.seek(dataOffset + size);
                }
            }
        }
        finally
        {
            file.delete();
        }
    }
}

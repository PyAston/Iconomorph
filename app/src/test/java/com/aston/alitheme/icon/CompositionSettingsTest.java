package com.aston.alitheme.icon;
import org.junit.Test;
import static org.junit.Assert.*;
public class CompositionSettingsTest
{
    @Test public void defaultsPreserveLegacyRendering()
    {
        CompositionSettings s=CompositionSettings.defaults();
        assertEquals(192,s.size);assertEquals(0,s.x);assertEquals(0,s.y);
        assertEquals(0,s.rotation);assertEquals(100,s.opacity);
        assertTrue(s.pattern);assertTrue(s.mask);assertTrue(s.border);
    }
    @Test public void clampsInvalidValues()
    {
        CompositionSettings s=new CompositionSettings(10000,-100,100,900,-1,false,false,false);
        assertEquals(192,s.size);assertEquals(-50,s.x);assertEquals(50,s.y);
        assertEquals(180,s.rotation);assertEquals(0,s.opacity);
        assertFalse(s.pattern);assertFalse(s.mask);assertFalse(s.border);
    }
}

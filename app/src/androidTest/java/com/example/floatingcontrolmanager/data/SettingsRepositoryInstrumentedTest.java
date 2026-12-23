package com.example.floatingcontrolmanager.data;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.floatingcontrolmanager.model.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class SettingsRepositoryInstrumentedTest {
    private void isolated(java.util.function.Consumer<SettingsRepository> test) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
            String name="settings_test_"+UUID.randomUUID();
            SharedPreferences prefs=c.getSharedPreferences(name,Context.MODE_PRIVATE);
            try { test.accept(new SettingsRepository(prefs)); }
            finally {
                prefs.edit().clear().commit();
                c.deleteSharedPreferences(name);
            }
        });
    }
    @Test public void savesRelativePositionAndDesiredSize() {
        isolated(r->{
            r.saveGeometry(new OverlayGeometry(110,210,112,112),
                    new AvailableBounds(10,50,1010,1850),2,400,300);
            OverlaySettings s=r.load();
            assertTrue(s.hasPosition); assertEquals(50f,s.positionXDp,0); assertEquals(80f,s.positionYDp,0);
            assertEquals(400f,s.expandedWidthDp,0); assertEquals(300f,s.expandedHeightDp,0);
        });
    }
    @Test public void listenerNotifiesOnceAndStopsAfterRemoval() {
        isolated(r->{
            List<SettingsRepository.ChangeKind> changes=new ArrayList<>();
            SettingsRepository.Listener l=(s,k)->changes.add(k);
            r.addListener(l); r.setOpacity(70); r.setOpacity(70); r.setSnapEnabled(false);
            assertEquals(2,changes.size()); assertEquals(SettingsRepository.ChangeKind.PREFERENCES,changes.get(0));
            r.removeListener(l); r.resetAll(); assertEquals(2,changes.size());
        });
    }
    @Test public void positionResetAndFullResetDiffer() {
        isolated(r->{
            r.saveGeometry(new OverlayGeometry(50,50,56,56),new AvailableBounds(0,0,500,500),1,350,260);
            r.setOpacity(55); r.setSnapEnabled(false);
            r.resetPosition(); OverlaySettings s=r.load();
            assertFalse(s.hasPosition); assertFalse(s.snapEnabled); assertEquals(55,s.opacityPercent);
            assertEquals(350f,s.expandedWidthDp,0);
            r.resetAll(); assertTrue(r.load().sameAs(OverlaySettings.defaults()));
        });
    }
    @Test public void twoRepositoriesObserveSameStoredData() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
            String name="settings_test_"+UUID.randomUUID();
            SharedPreferences prefs=c.getSharedPreferences(name,Context.MODE_PRIVATE);
            try {
                SettingsRepository a=new SettingsRepository(prefs); a.setOpacity(65);
                SettingsRepository b=new SettingsRepository(c.getSharedPreferences(name,Context.MODE_PRIVATE));
                assertEquals(65,b.load().opacityPercent);
            } finally { prefs.edit().clear().commit(); c.deleteSharedPreferences(name); }
        });
    }
}

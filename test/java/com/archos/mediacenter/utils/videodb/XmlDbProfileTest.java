package com.archos.mediacenter.utils.videodb;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.app.Application;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;

import com.archos.environment.ArchosUtils;
import com.archos.filecorelibrary.MetaFile2;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE, application = Application.class)
public class XmlDbProfileTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Before
    public void setUp() {
        ArchosUtils.setGlobalContext(ApplicationProvider.getApplicationContext());
        XmlDb.setProfile(null);
    }

    @After
    public void tearDown() {
        XmlDb.setProfile(null);
    }

    @Test
    public void sanitizeProfileNormalizesWhitespaceAndUnsafeChars() {
        assertNull(XmlDb.sanitizeProfile(null));
        assertNull(XmlDb.sanitizeProfile(""));
        assertNull(XmlDb.sanitizeProfile("   "));
        assertEquals("jose", XmlDb.sanitizeProfile("  jose  "));
        assertEquals("user_name_tv", XmlDb.sanitizeProfile("user.name/tv"));
    }

    @Test
    public void profileScopesXmlFilenameAndIsolatesOtherProfiles() {
        XmlDb.setProfile("jose");

        Uri videoUri = Uri.parse("smb://server/movies/Gravity.mkv");
        MetaFile2 joseFile = mockMetaFile(".Gravity.mkv.jose.42.archos.resume.xml", "smb://server/movies/.Gravity.mkv.jose.42.archos.resume.xml");
        MetaFile2 anaFile = mockMetaFile(".Gravity.mkv.ana.80.archos.resume.xml", "smb://server/movies/.Gravity.mkv.ana.80.archos.resume.xml");
        MetaFile2 sharedFile = mockMetaFile(".Gravity.mkv.15.archos.resume.xml", "smb://server/movies/.Gravity.mkv.15.archos.resume.xml");

        List<MetaFile2> candidates = Arrays.asList(anaFile, sharedFile, joseFile);
        List<MetaFile2> matched = XmlDb.extractAssociatedWithUriDbXmlMetafileFromList(candidates, videoUri);
        assertEquals(1, matched.size());
        assertEquals(".Gravity.mkv.jose.42.archos.resume.xml", matched.get(0).getName());

        assertEquals(42, XmlDb.extractResumePointForSpecificVideoFileFromListOfFiles(candidates, videoUri));
        assertEquals("Gravity.mkv", XmlDb.extractVideoFileNameFromNFOFileName(".Gravity.mkv.jose.42.archos.resume.xml"));
        assertNull(XmlDb.extractVideoFileNameFromNFOFileName(".Gravity.mkv.ana.80.archos.resume.xml"));
    }

    @Test
    public void emptyProfileUsesClassicFilenameAndIgnoresProfiledFiles() {
        XmlDb.setProfile("");

        Uri videoUri = Uri.parse("smb://server/movies/Gravity.mkv");
        MetaFile2 joseFile = mockMetaFile(".Gravity.mkv.jose.42.archos.resume.xml", "smb://server/movies/.Gravity.mkv.jose.42.archos.resume.xml");
        MetaFile2 sharedFile = mockMetaFile(".Gravity.mkv.15.archos.resume.xml", "smb://server/movies/.Gravity.mkv.15.archos.resume.xml");

        List<MetaFile2> candidates = Arrays.asList(joseFile, sharedFile);
        List<MetaFile2> matched = XmlDb.extractAssociatedWithUriDbXmlMetafileFromList(candidates, videoUri);
        assertEquals(1, matched.size());
        assertEquals(".Gravity.mkv.15.archos.resume.xml", matched.get(0).getName());
        assertEquals(15, XmlDb.extractResumePointForSpecificVideoFileFromListOfFiles(candidates, videoUri));
    }

    @Test
    public void writeAndParseXmlPersistsProfileInsideFileAndFiltersMismatchedProfile() throws Exception {
        VideoDbInfo entry = new VideoDbInfo(Uri.parse("smb://server/movies/Gravity.mkv"));
        entry.duration = 100_000;
        entry.resume = 50_000;
        entry.lastTimePlayed = 1700000000L;

        XmlDb.setProfile("jose");
        Uri expectedXmlUri = XmlDb.getXmlPath(entry);
        assertNotNull(expectedXmlUri);
        assertEquals(".Gravity.mkv.jose.50.archos.resume.xml", expectedXmlUri.getLastPathSegment());

        java.io.StringWriter writer = new java.io.StringWriter();
        writer.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        writer.append("<network_database>\n");
        XmlDb.writeXmlEntry(writer, entry);
        writer.append("</network_database>\n");
        String xmlContent = writer.toString();
        assertTrue("XML should contain <profile>jose</profile>", xmlContent.contains("<profile>jose</profile>"));

        XmlDb.ContentHandler joseHandler = new XmlDb.ContentHandler(expectedXmlUri);
        org.xml.sax.XMLReader parser = org.xml.sax.helpers.XMLReaderFactory.createXMLReader("org.xmlpull.v1.sax2.Driver");
        parser.setContentHandler(joseHandler);
        parser.parse(new org.xml.sax.InputSource(new java.io.StringReader(xmlContent)));
        VideoDbInfo parsedForJose = joseHandler.getResult();
        assertNotNull(parsedForJose);
        assertEquals(50_000, parsedForJose.resume);

        XmlDb.setProfile("ana");
        XmlDb.ContentHandler anaHandler = new XmlDb.ContentHandler(expectedXmlUri);
        parser.setContentHandler(anaHandler);
        parser.parse(new org.xml.sax.InputSource(new java.io.StringReader(xmlContent)));
        assertNull("Another profile must not accept jose's XML entry", anaHandler.getResult());
    }

    private static MetaFile2 mockMetaFile(String name, String uriString) {
        MetaFile2 mf = mock(MetaFile2.class);
        when(mf.getName()).thenReturn(name);
        when(mf.getUri()).thenReturn(Uri.parse(uriString));
        return mf;
    }
}

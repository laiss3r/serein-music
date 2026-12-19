package com.serein.music
import com.serein.music.data.LicensePolicy
import org.junit.Assert.*
import org.junit.Test
class LicensePolicyTest {
 @Test fun allowsIdentifiedCcBy() { assertTrue(LicensePolicy.allowed("CC BY-SA 4.0", "https://creativecommons.org/licenses/by-sa/4.0", "Author", "https://commons.wikimedia.org/wiki/File:example.ogg")) }
 @Test fun rejectsUnknownLicense() { assertFalse(LicensePolicy.allowed("Unknown", "", "Author", "https://commons.wikimedia.org/wiki/File:example.ogg")) }
 @Test fun rejectsUnsafeUrls() { assertFalse(LicensePolicy.trustedMediaUrl("https://upload.wikimedia.org.evil.test/a")); assertFalse(LicensePolicy.trustedMediaUrl("http://upload.wikimedia.org/a")) }
 @Test fun rejectsMissingAttribution() { assertFalse(LicensePolicy.allowed("CC BY 4.0", "https://creativecommons.org/licenses/by/4.0", "", "https://commons.wikimedia.org/wiki/File:a")) }
}

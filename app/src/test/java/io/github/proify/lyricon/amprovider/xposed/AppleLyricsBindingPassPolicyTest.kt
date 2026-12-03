package io.github.proify.lyricon.amprovider.xposed

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleLyricsBindingPassPolicyTest {
    @Test fun oldNativeBindCannotClaimNewSongOrPresentationRevision() {
        val context = AppleLyricsBindingDiagnosticContext(
            songId = "song", adapterClass = "adapter", adapterIdentity = 1,
            methodName = "bind", holder = Any(), position = 12,
            translationEnabled = true, pronunciationEnabled = true,
            presentationRevision = 9L,
        )
        assertFalse(context.contradictsPresentation("song", 9L))
        assertTrue(context.contradictsPresentation("other", 9L))
        assertTrue(context.contradictsPresentation(null, 9L))
        assertTrue(context.contradictsPresentation("song", 10L))
        assertFalse(context.copy(presentationRevision = -1L)
            .contradictsPresentation("song", 10L))
        assertTrue(context.copy(presentationRevision = -1L)
            .contradictsPresentation("other", 10L))
    }

    @Test fun twoAndThreeArgumentNativeBindingsUpdateSameHolderOnce() {
        val holder = Any()
        assertFalse(AppleLyricsBindingPassPolicy.isNestedForSameHolder(
            parentHolder = null, parentAdapterIdentity = null,
            holder = holder, adapterIdentity = 7,
        ))
        assertTrue(AppleLyricsBindingPassPolicy.isNestedForSameHolder(
            parentHolder = holder, parentAdapterIdentity = 7,
            holder = holder, adapterIdentity = 7,
        ))
    }

    @Test fun anotherHolderOrAdapterMustStillBind() {
        val holder = Any()
        assertFalse(AppleLyricsBindingPassPolicy.isNestedForSameHolder(
            parentHolder = holder, parentAdapterIdentity = 7,
            holder = Any(), adapterIdentity = 7,
        ))
        assertFalse(AppleLyricsBindingPassPolicy.isNestedForSameHolder(
            parentHolder = holder, parentAdapterIdentity = 7,
            holder = holder, adapterIdentity = 8,
        ))
    }
}

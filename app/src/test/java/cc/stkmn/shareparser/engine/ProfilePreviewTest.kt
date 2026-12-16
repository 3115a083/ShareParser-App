package cc.stkmn.shareparser.engine

import cc.stkmn.shareparser.data.*
import kotlin.test.*
import org.junit.Test

class ProfilePreviewTest {
    private fun profile()=Profile("p","Test",matchers=listOf(MatcherRule("ID:")),
        extractors=listOf(ExtractorRule("id","ID: ([A-Z]+)",required=true)),
        actions=listOf(ProcessingAction.Url("a","Öffnen",urlTemplate="https://example.org/?id={{id|url}}")))

    @Test fun legacyExamplesRemainReadableAndNewExamplesCheckOutputOptions() {
        val p = profile()
        val input = SharedPayload("ID: ABC")
        fun inspect(action: ProcessingAction) = ProfilePreviewEngine.inspect(p.copy(actions=listOf(action)), input)
        val url = p.actions.single() as ProcessingAction.Url
        val before = inspect(url)
        val legacy = ProfileExample(label="old", payload=input, expectedMatch=true,
            expectedValues=before.values, expectedActions=before.actionDigest(legacy=true))
        assertTrue(legacy.differences(p).isEmpty())
        assertNotEquals(before.actionDigest(), inspect(url.copy(openMode=UrlOpenMode.WEBVIEW)).actionDigest())
        val share = ProcessingAction.Share("s","Text")
        val digest = inspect(share).actionDigest()
        assertNotEquals(digest, inspect(share.copy(asFile=true)).actionDigest())
        assertNotEquals(digest, inspect(share.copy(mimeType="text/html")).actionDigest())
        assertNotEquals(digest, inspect(share.copy(fileMode=TextFileMode.SAVE)).actionDigest())
    }

    @Test fun previewsResolvedTargetsWithoutExecution() {
        val result=ProfilePreviewEngine.inspect(profile(),SharedPayload("ID: ABC"))
        assertTrue(result.matches)
        assertEquals("ABC",result.values["id"])
        assertEquals("https://example.org/?id=ABC",result.actions.single().fields["URL"])
        assertTrue(result.actions.single().confirm)
    }
    @Test fun missingRequiredValueIsVisible() {
        val result=ProfilePreviewEngine.inspect(profile(),SharedPayload("ID: 123"))
        assertTrue(result.error.contains("Pflichtfeld"))
    }
    @Test fun localExampleDetectsExtractionAndActionChanges() {
        val p=profile();val input=SharedPayload("ID: ABC")
        val result=ProfilePreviewEngine.inspect(p,input)
        val test=ProfileExample(label="ABC",payload=input,expectedMatch=true,
            expectedValues=result.values,expectedActions=result.actionDigest(),digestVersion=2)
        assertTrue(test.differences(p).isEmpty())
        val changed=p.copy(actions=listOf(ProcessingAction.Url("a","Öffnen",urlTemplate="https://other.example/{{id}}")))
        assertTrue(test.differences(changed).contains("Aktionsplan geändert"))
        val broken=p.copy(extractors=listOf(ExtractorRule("id","ID: (.)")))
        assertTrue(test.differences(broken).any {it.contains("Variable")})
    }
    @Test fun negativeExampleDetectsRecognitionRegression() {
        val p=profile();val input=SharedPayload("unrelated")
        val result=ProfilePreviewEngine.inspect(p,input)
        assertFalse(result.matches)
        val test=ProfileExample(label="negativ",payload=input,expectedMatch=false,
            expectedValues=result.values,expectedActions=result.actionDigest(),digestVersion=2)
        assertTrue(test.differences(p).isEmpty())
        assertTrue(test.differences(p.copy(matchers=emptyList(),extractors=emptyList()))
            .any {it.contains("Profilzuordnung")})
    }
    @Test fun skippedActionHasNoResolvedSideEffectsAndWebhookIsMarked() {
        val action=ProcessingAction.Webhook("w","Webhook",urlTemplate="https://127.0.0.1:1/",
            mode=WebhookMode.ALWAYS,condition=ActionCondition(listOf(ActionConditionClause("id",ActionConditionMode.EMPTY))))
        val result=ProfilePreviewEngine.inspect(profile().copy(actions=listOf(action)),SharedPayload("ID: ABC"))
        assertFalse(result.actions.single().available)
        assertTrue(result.actions.single().fields.isEmpty())
        assertTrue(result.actions.single().automaticWebhook)
    }
}

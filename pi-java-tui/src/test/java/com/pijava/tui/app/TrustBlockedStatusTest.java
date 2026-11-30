package com.pijava.tui.app;

import org.junit.jupiter.api.Test;

import com.pijava.coding.agent.extension.ExtensionBlockedStatus;
import com.pijava.coding.agent.extension.ExtensionUiDialogOptions;
import com.pijava.tui.util.ProgramStatusProtocol;

import static org.assertj.core.api.Assertions.assertThat;

/** B305：{@code project_trust}／扩展对话框的 OSC 7501 kind（pi 642a705e1）。 */
class TrustBlockedStatusTest {

    @Test
    void defaultsToQuestionAndUsesTitleFirstLine() {
        var status = ExtensionDialogStatus.blocked(null, "Pick one\nsecond line");
        assertThat(status.kind()).isEqualTo(ProgramStatusProtocol.Kind.QUESTION);
        assertThat(status.message()).isEqualTo("Pick one");
    }

    @Test
    void honorsExplicitPermissionAndAuth() {
        assertThat(ExtensionDialogStatus.blocked(
            new ExtensionUiDialogOptions(null, null, "permission"), "Trust project folder?")
            .kind()).isEqualTo(ProgramStatusProtocol.Kind.PERMISSION);
        assertThat(ExtensionDialogStatus.blocked(
            new ExtensionUiDialogOptions(null, null, "auth"), "Sign in").kind())
            .isEqualTo(ProgramStatusProtocol.Kind.AUTH);
    }

    @Test
    void unknownKindFallsBackToQuestion() {
        assertThat(ExtensionDialogStatus.blocked(
            new ExtensionUiDialogOptions(null, null, "nonsense"), "Title").kind())
            .isEqualTo(ProgramStatusProtocol.Kind.QUESTION);
    }

    @Test
    void confirmAppliesPermissionDefaultButKeepsExplicitKind() {
        var injected = ExtensionDialogStatus.withBlockedKind(null, "permission");
        assertThat(injected.blockedKind()).isEqualTo("permission");

        var explicit = new ExtensionUiDialogOptions(null, 1000L, "question");
        assertThat(ExtensionDialogStatus.withBlockedKind(explicit, "permission"))
            .isSameAs(explicit);
    }

    @Test
    void blockedStatusExposesAuthFactory() {
        assertThat(ExtensionBlockedStatus.auth("Sign in").kind()).isEqualTo("auth");
    }
}

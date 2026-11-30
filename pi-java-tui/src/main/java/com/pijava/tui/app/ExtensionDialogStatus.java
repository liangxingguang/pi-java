package com.pijava.tui.app;

import org.jspecify.annotations.Nullable;

import com.pijava.coding.agent.extension.ExtensionUiDialogOptions;
import com.pijava.tui.util.ProgramStatusProtocol;
import com.pijava.tui.util.ProgramStatusReporter.BlockedStatus;

/** pi {@code dialogBlockedStatus(kind,title)}（program-status-reporter.ts:8）对位，B305。 */
final class ExtensionDialogStatus {

    private ExtensionDialogStatus() {
    }

    /** 取标题首行；未声明 blockedKind ⇒ question，未知 kind 回落 question。 */
    static BlockedStatus blocked(@Nullable ExtensionUiDialogOptions opts, String title) {
        var wire = opts != null && opts.blockedKind() != null
            ? opts.blockedKind() : "question";
        var kind = ProgramStatusProtocol.Kind.fromWire(wire);
        return new BlockedStatus(
            kind != null ? kind : ProgramStatusProtocol.Kind.QUESTION, firstLine(title));
    }

    /** 套用默认 blockedKind（未显式声明时）；confirm 用 {@code "permission"}。 */
    static ExtensionUiDialogOptions withBlockedKind(
            @Nullable ExtensionUiDialogOptions opts, String kind) {
        if (opts != null && opts.blockedKind() != null) {
            return opts;
        }
        return new ExtensionUiDialogOptions(
            opts == null ? null : opts.signal(),
            opts == null ? null : opts.timeoutMillis(), kind);
    }

    private static String firstLine(String text) {
        return text == null ? "" : text.split("\\r?\\n", 2)[0].trim();
    }
}

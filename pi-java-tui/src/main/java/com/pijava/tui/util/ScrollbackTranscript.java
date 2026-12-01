package com.pijava.tui.util;

import java.util.List;

import com.pijava.ai.message.ContentBlock;
import com.pijava.tui.component.ChatMessage;
import com.pijava.tui.component.ImagePlacement;
import com.pijava.tui.component.LogicalLine;
import com.pijava.tui.component.MetaKind;
import com.pijava.tui.component.MessageBubble;
import com.pijava.tui.component.RenderRow;
import com.pijava.tui.util.TextLayout;

import dev.tamboui.text.Line;

/**
 * Prints the chat transcript into the terminal's native scrollback (Codex
 * raw-output mode). Committed messages append as styled blocks above the
 * inline bottom region; the streaming draft is not printed into the
 * scrollback (in-place rewrites corrupt Windows ConPTY output), so the
 * response lands once, at TextEnd.
 *
 * <p>Blocks are wrapped at the terminal width before printing, so the
 * terminal never wraps a printed line on its own.</p>
 */
public final class ScrollbackTranscript {

    /** Output target for one styled terminal line. */
    public interface Sink {

        /** Appends one styled line to the scrollback. */
        void println(Line line);

        /**
         * Appends one terminal image above the scrollback (regular mode, R14).
         * The image occupies {@code placement.rows()} rows; the remaining rows
         * arrive as empty {@link #println(Line)} calls from the same block.
         *
         * @param placement the image payload
         */
        default void printlnImage(ImagePlacement placement) {
            println(Line.empty());
        }

        /**
         * Rewrites the last {@code lineCount} printed lines in place (the
         * streaming draft). Must return {@code false} when rewriting is
         * unsafe (the block scrolled off the top), in which case the caller
         * stops updating and lets the final message append normally.
         */
        boolean replaceLastBlock(int lineCount, List<Line> block);
    }

    private final Sink sink;
    private int printedMessages;
    private boolean draftVisible = true;

    /**
     * Creates the scrollback printer writing through the given sink.
     *
     * @param sink the styled-line output target
     */
    public ScrollbackTranscript(Sink sink) {
        this.sink = sink;
    }

    /** Committed messages printed so far (test hook). */
    public int printedMessages() {
        return printedMessages;
    }

    /** Whether the streaming draft is still being rewritten in place. */
    public boolean draftVisible() {
        return draftVisible;
    }

    /**
     * Brings the scrollback in line with the current model. Call on the
     * render thread once per frame, before redrawing the bottom region.
     */
    public void sync(List<ChatMessage> messages, ChatMessage draft, int width) {
        int size = messages.size();
        while (printedMessages < size) {
            ChatMessage message = messages.get(printedMessages);
            printBlock(message, width);
            printedMessages++;
        }

        if (draft == null) {
            draftVisible = true;
            return;
        }
        // Raw-scrollback mode deliberately does NOT stream the draft into the
        // scrollback: in-place rewrites (cursor-up + erase + rewrite above the
        // bottom region) race with insert-line handling on Windows ConPTY and
        // scramble the response text. The committed assistant message prints
        // normally at TextEnd instead.
        draftVisible = true;
    }

    private void printBlock(ChatMessage message, int width) {
        for (RenderRow row : blockRows(message, width)) {
            if (row.image() != null) {
                sink.printlnImage(row.image());
            } else {
                sink.println(TextLayout.toLine(row));
            }
        }
    }

    /** Wraps a message at the terminal width and styles each row. */
    private static List<RenderRow> blockRows(ChatMessage message, int width) {
        List<LogicalLine> logical = MessageBubble.lines(message);
        return TextLayout.wrap(logical, Math.max(1, width));
    }


    private static String joinText(ChatMessage message) {
        return switch (message) {
            case ChatMessage.User(String text) -> text;
            case ChatMessage.Assistant(var blocks, _, _) -> joinText(blocks);
            case ChatMessage.ToolCall(String name, String arguments) -> name + " " + arguments;
            case ChatMessage.ToolRunning(String name, String arguments, var content, _, _) ->
                name + " " + arguments + "\n" + joinText(content);
            case ChatMessage.BashRunning(String command, String output, _) ->
                command + "\n" + output;
            case ChatMessage.ToolResult(var content, boolean isError, _, _) -> joinText(content);
            case ChatMessage.Error(String text) -> text;
            case ChatMessage.System(String text, MetaKind kind) -> text;
            case ChatMessage.TurnSeparator(String label) -> label;
            case ChatMessage.Markdown(String text) -> text;
            // L7 W2：卡类消息进 raw scrollback 时取正文（卡没有单串形态）。
            case ChatMessage.CompactionCard(_, String summary, _, _) -> summary;
            case ChatMessage.BranchCard(String summary, _, _) -> summary;
            case ChatMessage.SkillCard(String name, String content, _, _, _) -> name + " " + content;
            case ChatMessage.BashCard(String command, String output, _, _, _, _, _) -> command + "\n" + output;
            case ChatMessage.Padded(var inner, int pad) -> joinText(inner);
        };
    }

    private static String joinText(List<ContentBlock> blocks) {
        var builder = new StringBuilder();
        for (var block : blocks) {
            if (block instanceof ContentBlock.TextContent(String text, _)) {
                builder.append(text);
            }
        }
        return builder.toString();
    }
}

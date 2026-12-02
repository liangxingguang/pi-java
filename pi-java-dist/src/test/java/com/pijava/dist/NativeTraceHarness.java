package com.pijava.dist;

import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import com.pijava.ai.message.ContentBlock;
import com.pijava.ai.message.Message;
import com.pijava.agent.entry.Entry;
import com.pijava.agent.entry.ProvisionedEntry;
import com.pijava.agent.record.LaneRecord;
import com.pijava.agent.record.NewRecord;
import com.pijava.agent.session.EntryQuery;
import com.pijava.agent.session.RecordQuery;
import com.pijava.agent.session.jsonl.JsonlSessionCreateOptions;
import com.pijava.agent.session.jsonl.JsonlSessionRepository;

/** B310 Tracing Agent 夹具：写并读回一条 JSONL 会话，触发 sealed record 的 Jackson 反射。 */
public final class NativeTraceHarness {

    private NativeTraceHarness() {
    }

    /**
     * 入口；由 CI 的 Tracing Agent 以 {@code config-merge-dir} 运行。
     *
     * @param args 未使用
     * @throws Exception 会话读写失败
     */
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("pi-trace-harness");
        var repo = JsonlSessionRepository.over(dir);
        var session = repo.create(new JsonlSessionCreateOptions(null, "cwd", null, null));

        var msg = new Message.AssistantMessage(List.of(
            new ContentBlock.TextContent("calling tool"),
            new ContentBlock.ToolUseContent("call-1", "bash", Map.of("cmd", "ls"))));
        session.appendEntry(new ProvisionedEntry<>(
            new Entry.Message("m1", 0, null, null, msg, null)), "main");
        session.appendRecord(new NewRecord<>(new LaneRecord.OperationStarted(
            "r1", 0, "main", null, null,
            new LaneRecord.OperationStarted.Run(List.of(), List.of(), null, null))));
        session.appendMessage(new Message.ToolResultMessage("call-1", "bash",
            List.of(new ContentBlock.TextContent("ok")), false));
        session.storage().drain();

        var entries = session.findEntries(EntryQuery.all());
        var records = session.findRecords(RecordQuery.all());
        System.out.println("entries=" + entries.size() + " records=" + records.size());
        session.close();
    }
}

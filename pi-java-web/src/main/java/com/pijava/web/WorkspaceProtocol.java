package com.pijava.web;

import com.fasterxml.jackson.annotation.JsonInclude;

/** 工作区 DTO（web 独有面）。消息类型在 WebProtocol 内（sealed 接口同文件约束）。 */
final class WorkspaceProtocol {

    private WorkspaceProtocol() {}

    /** 工作区登记项：id 稳定，path 为 realpath 规范化目录，title 可改。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record WorkspaceEntry(String id, String path, String title) {
    }
}

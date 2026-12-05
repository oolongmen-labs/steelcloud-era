package com.steelcloud.industry.content;

import net.minecraft.text.Text;

import java.util.List;

/**
 * 机械端口的读表接口：让主模块（命令、将来的 GUI）能在不认识 Create 类的前提下读兼容方块的状态。
 */
public interface MechanicalPort extends DiagnosticProvider {
    List<Text> statusLines();

    @Override
    default List<Text> diagnosticLines() {
        return statusLines();
    }
}

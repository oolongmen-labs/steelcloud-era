package com.steelcloud.industry.content;

import net.minecraft.text.Text;

import java.util.List;

/**
 * 可被「检测仪」读取的装置：把自身状态整理成若干行文本。
 *
 * <p>检测仪是纯客户端 HUD，但数据必须由服务端给（能量、进度这些只在服务端 tick 里更新），
 * 所以这里的实现在服务端被调用，结果打包发回客户端。
 */
public interface DiagnosticProvider {
    List<Text> diagnosticLines();

    /** 面板标题，默认用方块名，特殊装置可覆盖。 */
    default Text diagnosticTitle() {
        return Text.empty();
    }
}

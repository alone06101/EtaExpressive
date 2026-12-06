## 改了什么

<!-- 一句话说明本次改动，必要时补 3 行以内的要点 -->

## 影响面

- [ ] 主流程 / 会话
- [ ] 语音（豆包 / 离线 sherpa / 多云 ASR）
- [ ] 插件与扩展（.etaplugin、QuickJS 沙箱）
- [ ] 设置页与导航
- [ ] 构建脚本 / CI

## 验证

- [ ] 本地已跑 tools/preflight.py
- [ ] 本地已跑 Python 契约测试（app/src/test/python）
- [ ] CI「Plugin Runtime Compile Check」绿：:app:compileDebugKotlin 与 :app:compileCoexistKotlin 均通过
- [ ] 涉及 UI 的改动已在真机验证（请写明机型与 ROM 版本）
- [ ] 涉及语音的改动已过四用例：豆包原链路 / 多云接管 / 均未配置的提示 / 熄屏停录

## 整块移植时的额外要求

从上游或衍生分支整体搬代码时，请把「与上游的差异」和「回滚方式」写进 docs/ 并在描述里链接。
可参考 docs/PR-eta-flat-port.md 的写法（能力 / 适配差异 / 关键文件 / 验证 / 风险与回滚 / 许可）。

## 许可

- [ ] 新增第三方代码或资源已在 assets/licenses 或第三方声明中登记
- [ ] GPL-3.0 衍生部分保留上游版权声明

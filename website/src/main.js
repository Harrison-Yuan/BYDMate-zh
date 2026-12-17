/* DiKa landing page — language toggle, demo tabs, scroll reveal, header state. */

import "./styles.css";

(function () {
  "use strict";

  var STORAGE_KEY = "dika-lang";

  var I18N = {
    zh: {
      "meta.title": "DiKa — 比亚迪 DiLink 上的语音 AI 智能体",
      "meta.description": "DiKa 把比亚迪 DiLink 车机变成听得懂人话、能直接控车的语音 AI 智能体：中文、英语、俄语、西班牙语本地语音识别，30 多个工具的 AI 智能体，100+ 车控命令、导航、媒体与自动化。不填密钥不联网。",
      "meta.ogTitle": "DiKa — 比亚迪 DiLink 上的语音 AI 智能体",
      "meta.ogDesc": "按下方向盘语音键说一句话：读车况、控车窗空调、规划导航、放音乐、建自动化。本地优先，装好就能用。",
      "meta.twitterTitle": "DiKa — 比亚迪 DiLink 上的语音 AI 智能体",
      "meta.twitterDesc": "按下方向盘语音键说一句话：读车况、控车窗空调、规划导航、放音乐、建自动化。",
      "skip": "跳到主要内容",
      "lang.switchAria": "Switch to English",
      "nav.aria": "主导航",
      "nav.demo": "对话",
      "nav.features": "功能",
      "nav.flow": "流程",
      "nav.faq": "常见问题",
      "nav.github": "GitHub",
      "nav.download": "下载",

      "hero.badge": "为比亚迪 DiLink 打造 · 装好就能用 · 本地优先",
      "hero.h1a": "按下方向盘按键",
      "hero.h1b": "车就听懂了",
      "hero.lead": "DiKa 把 DiLink 车机变成一个能听会说、能直接动手的语音 AI 智能体：读车况、控车窗空调、规划导航、放音乐、建自动化——不用掏手机，也不用背口令。",
      "hero.cta1": "下载 DiKa",
      "hero.cta2": "在 GitHub 上查看",
      "hero.meta": "Android 10+ · DiLink 3.0–6 · 需要无线 ADB",
      "hero.caption": "助手标签页就是控制台：一眼看出链路是否就绪，最近一轮说了什么、做了什么。",
      "hero.mockAria": "DiKa 助手控制台界面示意",

      "mock.title": "助手",
      "mock.status": "语音链路已就绪",
      "mock.tile1k": "麦克风",
      "mock.tile1v": "已授权",
      "mock.tile2k": "方向盘键",
      "mock.tile2v": "语音键",
      "mock.tile3k": "语音识别",
      "mock.tile3v": "本地中文",
      "mock.tile4k": "车辆连接",
      "mock.tile4v": "ADB 正常",
      "mock.you": "你",
      "mock.user": "打开座椅加热，顺便看看还剩多少电",
      "mock.agent": "主驾座椅加热已开到 2 档。当前电量 76%，预计还能跑 412 公里。",
      "mock.listening": "正在聆听…",
      "mock.hint": "再按一次结束对话",

      "stats.1v": "12 种",
      "stats.1t": "语言助手",
      "stats.1d": "中文、英语、俄语、西班牙语可离线识别，其余 8 种联网可用",
      "stats.2v": "30+",
      "stats.2t": "智能体工具",
      "stats.2d": "车控、导航、媒体、行程充电查询与自动化",
      "stats.3v": "100+",
      "stats.3t": "车控命令",
      "stats.3d": "封闭白名单，带车速限制与确认窗口",
      "stats.4v": "0 个",
      "stats.4t": "必需密钥",
      "stats.4d": "常用车控装完就能用；自由问答再填密钥",

      "demo.eyebrow": "先看它怎么干活",
      "demo.h2": "一句人话，交给 DiKa",
      "demo.p": "不用记固定口令。常用指令在本地直接执行，其余交给智能体拆解、调用工具，再用你的语言回答。",
      "demo.tab.0": "车况",
      "demo.tab.1": "空调（离线）",
      "demo.tab.2": "导航",
      "demo.tab.3": "数据统计",
      "demo.tab.4": "自动化",
      "demo.tab.5": "媒体",
      "demo.you": "你",
      "demo.tabsAria": "对话示例",
      "demo.tools": "调用工具",
      "demo.note": "以上为功能示例，实际回答取决于你配置的模型与车辆当前状态。",

      "flow.eyebrow": "三步完成一次对话",
      "flow.h2": "从开口到车回应，中间不用碰屏幕",
      "flow.p": "语音助手默认开启，没有向导，也没有“总开关”。装好后按一下方向盘语音键，就能开始。",
      "flow.s1t": "按一下方向盘语音键",
      "flow.s1d": "Leopard 3 出厂就是原车语音键；其他车型可以在设置里现按现学。屏幕上会出现可拖动的「正在聆听」悬浮提示。",
      "flow.s2t": "本地先听懂，再交给智能体",
      "flow.s2d": "常用车控命令由本地短语表立即执行，不需要联网，也不需要密钥；其余的话交给 AI 智能体理解、拆解并调用工具。",
      "flow.s3t": "直接动手，危险动作先问你",
      "flow.s3d": "智能体可以控车、导航、放歌、建自动化、查数据；解锁、开后备箱、关哨兵这类动作会先弹出「取消 / 执行」等你确认。",

      "feat.eyebrow": "核心能力",
      "feat.h2": "一个助手，接管车机里外",
      "feat.p": "把原车语音、车辆数据、导航、媒体和自动化收进一个对话入口。",
      "feat.0t": "语音 AI 智能体",
      "feat.0d": "30 多个工具：实时车况、车身控制、导航地点、媒体播放、自动化、行程与充电统计。支持连续追问，回答直接用语音说出来。",
      "feat.1t": "离线也能用",
      "feat.1d": "中文、英语、俄语、西班牙语在车机本地识别（中文默认 74 MB，可选 SenseVoice 155 MB）；常用车控离线执行；离线神经语音合成。",
      "feat.2t": "装好就能开口",
      "feat.2d": "没有首次启动向导，也没有“总开关”。装完默认简体中文并直接进入助手页；连上 Wi-Fi 自动下载中文识别模型。",
      "feat.3t": "100+ 车控命令",
      "feat.3d": "车窗天窗、空调温度风量、座椅加热通风、方向盘与后视镜加热、灯光门锁、后备箱、尾翼、驾驶模式、雨刷维修位、HUD、热点与屏幕。",
      "feat.4t": "导航与出行",
      "feat.4d": "支持车机上的高德系地图（比亚迪自带地图优先，没有应答的地图时交给系统地图）；搜地点、回家/去公司、找充电站、算续航够不够，还能把导航投到仪表盘。",
      "feat.5t": "自动化 WHEN→THEN",
      "feat.5d": "参数触发 → 车辆动作；支持方向盘按键、语音教学、定时任务。语音直接创建场景，规则可分享和导入，导入前可预览。",
      "feat.6t": "车况与数据",
      "feat.6d": "读取 BMS 真实能耗、电芯均衡、12V、SoH、行程和充电记录，自动识别混动车型；这些数据直接供智能体查询和自动化使用。",
      "feat.7t": "安全：不伤害",
      "feat.7d": "不提供制动、转向、定速巡航、ADAS 与安全气囊命令。车窗 120 km/h、天窗 80 km/h、解锁 30 km/h 等限制对智能体和自动化同样生效。",
      "feat.8t": "隐私与控制权",
      "feat.8d": "不填密钥就不会联网；密钥只保存在车机本地，只发给你配置的服务商；语音日志只存本机；可一键关闭原车语音助手避免抢唤醒。",

      "compare.eyebrow": "为什么不是原车助手",
      "compare.h2": "原车只能听口令，DiKa 能听懂你要做什么",
      "compare.p": "同样坐在车里，三种方式做同一件事的差别。",
      "compare.col1": "常见方案",
      "compare.col2": "DiKa",
      "compare.r1l": "原车语音：只会固定口令，切歌、开窗分散在不同入口",
      "compare.r1r": "日常说话就行：连续追问、组合操作、调用 30+ 工具",
      "compare.r2l": "手机 / 云端助手：语音和车辆数据要上传，还要账号和订阅",
      "compare.r2r": "中英俄西本地识别，常用车控离线执行；不填密钥不联网",
      "compare.r3l": "车机屏幕只管显示：电量、续航、行程、充电要到处翻",
      "compare.r3r": "一句话问出来：车况、续航、行程、充电、故障码，还能顺手建自动化",

      "req.eyebrow": "运行环境",
      "req.h2": "装之前，先确认这些",
      "req.p": "主要面向比亚迪 DiLink 车机，Android 10 及以上，arm64 架构。",
      "req.col1": "项目",
      "req.col2": "要求",
      "req.r1k": "车机",
      "req.r1v": "DiLink 3.0 / 4.0 / 5.0 / 5.1 / 6（含 UI7 固件）",
      "req.r2k": "系统",
      "req.r2v": "Android 10（SDK 29）及以上，arm64-v8a",
      "req.r3k": "ADB",
      "req.r3v": "车辆读写与控车需要无线 ADB；DiLink 3/4 可自助开启，DiLink 5 需解锁工程菜单",
      "req.r4k": "网络",
      "req.r4v": "离线车控不需要网络；自由问答、联网语言、在线语音和模型下载需要 Wi-Fi",
      "req.r5k": "存储",
      "req.r5v": "中文识别模型约 74 MB（SenseVoice 155 MB 可选），语音包与检测器另计",
      "req.r6k": "车型",
      "req.r6v": "Leopard 3 已验证；支持 Sea Lion 07、Song、Atto 3、Seal、Han 及部分 DM-i / DM-o 混动",
      "req.note": "DiLink 5 的 ADB 被固件锁定，需要凭车机二维码远程解锁工程菜单，属于社区流程而非官方流程，请阅读指南中的风险说明。",

      "faq.eyebrow": "常见问题",
      "faq.h2": "你可能想先知道这些",
      "faq.p": "更细的选项说明、命令目录和排障步骤在 GitHub 的 README 里。",
      "faq.q1": "DiKa 免费吗？",
      "faq.a1": "采用 MIT License，个人与商业用途均可免费使用。DiKa 基于上游 BYDMate 修改，感谢原作者 AndyShaman 的工作。",
      "faq.q2": "没有网络能用吗？",
      "faq.a2": "能。中文、英语、俄语、西班牙语的语音识别在车机本地完成，常用车控命令由本地短语表执行。自由问答、联网搜索、天气、在线语音和其他 8 种语言需要网络与密钥。",
      "faq.q3": "一定要填 API 密钥吗？",
      "faq.a3": "不需要。只使用车窗、空调、座椅加热、音量这类常用车控时，不填密钥也能用。想要自由问答和联网能力，在设置 → 助手 → 连接方式里填 OpenRouter 密钥，或自定义 OpenAI 兼容服务（如 DeepSeek）。",
      "faq.q4": "一定要开 ADB 吗？",
      "faq.a4": "车辆读写和控车功能依赖无线 ADB，包括实时数值、自动化、仪表盘投射、分屏、HUD、盲区摄像头和语音控车。DiLink 3/4 可以用 BydDevelopmentTools 自助开启；DiLink 5 的 ADB 被锁定，需要按指南远程解锁工程菜单。",
      "faq.q5": "2026 年后的固件重启后 ADB 会关闭怎么办？",
      "faq.a5": "在设置 → 服务与数据 → 车机系统里开启「重启后恢复 ADB」，并保持车机连着 Wi-Fi。应用会通过 Android 无线调试自动把 ADB 拉起来；Android 10 车机不支持这种方式。",
      "faq.q6": "支持哪些车型？",
      "faq.a6": "在 Leopard 3（方程豹豹3）上验证，README 列出 Sea Lion 07、Song、Atto 3、Seal、Han 以及部分 DM-i / DM-o 混动车型。其他车型需要自行测试，ADB 可用是前提。",
      "faq.q7": "会控制刹车、转向之类的吗？",
      "faq.a7": "不会。DiKa 不提供制动、转向、定速巡航、驾驶辅助和安全气囊的命令。所有车辆命令来自应用内置的封闭白名单，并受车速限制和确认窗口约束。",
      "faq.q8": "会上传我的语音或车辆数据吗？",
      "faq.a8": "不填密钥就不会联网。密钥只保存在车机本地数据库，只发送给你配置的服务商；语音日志只存在车机本机，随日志录制导出。未配置密钥时，离开车机的只有更新检查、地图瓦片和模型下载等必要请求。",
      "faq.q9": "和原车语音助手冲突吗？",
      "faq.a9": "可以在设置 → 助手 → 更多里打开「关闭原车语音助手」，避免两边同时被唤醒。这个改动可逆：关闭开关并重启车机即可恢复。卸载 DiKa 之前请先关闭它，否则原车助手会一直保持关闭。",
      "faq.q10": "界面支持哪些语言？",
      "faq.a10": "应用界面只有简体中文和英语，在设置 → 外观里切换。助手的语音语言是独立设置，支持 12 种：中文、英语、俄语、西班牙语可离线，其余 8 种需要 OpenRouter 密钥。",
      "faq.q11": "怎么安装和更新？",
      "faq.a11": "从 GitHub Releases 下载 APK，用 U 盘、局域网或 adb install 传到 DiLink 安装。应用内可以在设置 → 应用里检查更新。首次打开没有向导，直接进入助手页。",
      "faq.q12": "按了按键助手没反应怎么办？",
      "faq.a12": "助手标签页就是控制台，会按顺序显示麦克风、悬浮窗、方向盘按键、无障碍服务、识别模型、语音包、密钥和 ADB 的就绪状态；哪一项没就绪，点对应的卡片去修复。",

      "dl.eyebrow": "安装",
      "dl.h2": "把 DiKa 装进你的车机",
      "dl.p": "APK 通过 GitHub Releases 分发。装好后没有首次启动向导，打开就是助手页。",
      "dl.card1.title": "DiKa APK",
      "dl.card1.sub": "Android 10+ · arm64-v8a · DiLink 3.0–6",
      "dl.card1.btn": "下载最新版",
      "dl.card1.link": "全部版本与更新日志",
      "dl.card1.note": "首次安装需允许安装未知来源应用。",
      "dl.card2.title": "先激活无线 ADB",
      "dl.card2.sub": "车辆读写与控车的前提；DiLink 3/4 可自助开启，DiLink 5 需要解锁工程菜单。",
      "dl.card2.btn": "查看 ADB 激活指南",
      "dl.card2.link": "README 安装说明",
      "dl.card2.note": "DiLink 5 指南为社区流程，请先阅读风险与替代方案。",
      "dl.s1t": "激活无线 ADB",
      "dl.s1d": "DiLink 3/4 进入工程应用 BydDevelopmentTools 开启调试；DiLink 5 按中文指南解锁工程菜单。",
      "dl.s2t": "安装 APK",
      "dl.s2d": "从 Releases 下载 APK，用 U 盘、局域网或 adb install 装到车机。",
      "dl.s3t": "授权并允许调试",
      "dl.s3d": "首次启动时在 DiLink 弹出的「Allow ADB debugging」窗口点 Allow，并勾选「Always allow from this computer」。",
      "dl.s4t": "连 Wi-Fi，开口说话",
      "dl.s4d": "中文识别模型会自动下载；按方向盘语音键即可使用。需要自由问答时，再在设置里填入连接密钥。",
      "dl.note": "2026 年夏天以后的 2606 固件每次重启都会关闭 ADB 端口：请开启「重启后恢复 ADB」并保持 Wi-Fi 连接。",
      "dl.disclaimer": "修改车机设置与解锁 ADB 存在风险，请阅读指南并自行评估；DiKa 不提供 ADB 解锁服务。",

      "cta.h2": "车已经停在楼下了",
      "cta.p": "剩下的交给 DiKa：按下方向盘语音键，开口就行。",
      "cta.btn1": "下载 DiKa",
      "cta.btn2": "给个 Star",

      "footer.tag": "比亚迪 DiLink 上的语音 AI 智能体",
      "footer.col1": "产品",
      "footer.col2": "资源",
      "footer.col3": "许可",
      "footer.lic2": "第三方声明",
      "footer.lic3": "ADB 激活指南",
      "footer.copy": "© 2026 Harrison Yuan. DiKa 基于 BYDMate 修改，感谢原作者 AndyShaman。",
      "footer.note": "软件许可仅覆盖程序本身；使用车辆控制与车机修改功能前，请阅读安全说明并自行评估风险。"
    },

    en: {
      "meta.title": "DiKa — The voice AI agent for BYD DiLink",
      "meta.description": "DiKa turns a BYD DiLink head unit into a voice AI agent that understands plain speech and acts on your car: on-device recognition in Chinese, English, Russian and Spanish, an AI agent with 30+ tools, 100+ vehicle commands, navigation, media and automation. No key, no cloud.",
      "meta.ogTitle": "DiKa — The voice AI agent for BYD DiLink",
      "meta.ogDesc": "Press the steering-wheel voice key and just talk: read car status, control windows and climate, plan routes, play music, build automations. Local-first, ready out of the box.",
      "meta.twitterTitle": "DiKa — The voice AI agent for BYD DiLink",
      "meta.twitterDesc": "Press the steering-wheel voice key: read car status, control climate, navigate, play music, build automations.",
      "skip": "Skip to main content",
      "lang.switchAria": "切换到中文",
      "nav.aria": "Main navigation",
      "nav.demo": "Demo",
      "nav.features": "Features",
      "nav.flow": "Flow",
      "nav.faq": "FAQ",
      "nav.github": "GitHub",
      "nav.download": "Download",

      "hero.badge": "Built for BYD DiLink · Ready out of the box · Local-first",
      "hero.h1a": "Press the wheel key",
      "hero.h1b": "The car understands",
      "hero.lead": "DiKa turns a DiLink head unit into a voice AI agent that listens, answers and acts: read live car status, control windows and climate, plan routes, play music and build automations — no phone needed, no memorised commands.",
      "hero.cta1": "Download DiKa",
      "hero.cta2": "View on GitHub",
      "hero.meta": "Android 10+ · DiLink 3.0–6 · Wireless ADB required",
      "hero.caption": "The Assistant tab is the console: see at a glance whether the voice loop is ready, and what the last round said and did.",
      "hero.mockAria": "DiKa Assistant console mockup",

      "mock.title": "Assistant",
      "mock.status": "Voice loop ready",
      "mock.tile1k": "Microphone",
      "mock.tile1v": "Granted",
      "mock.tile2k": "Wheel key",
      "mock.tile2v": "Voice key",
      "mock.tile3k": "Recognition",
      "mock.tile3v": "On-device ZH",
      "mock.tile4k": "Car link",
      "mock.tile4v": "ADB OK",
      "mock.you": "You",
      "mock.user": "Turn on seat heating, and check how much charge is left",
      "mock.agent": "Driver seat heating is at level 2. Battery is 76%, about 412 km remaining.",
      "mock.listening": "Listening…",
      "mock.hint": "Press the key again to end",

      "stats.1v": "12",
      "stats.1t": "Assistant languages",
      "stats.1d": "Chinese, English, Russian and Spanish work offline; 8 more with a key",
      "stats.2v": "30+",
      "stats.2t": "Agent tools",
      "stats.2d": "Vehicle control, navigation, media, trip and charge queries, automation",
      "stats.3v": "100+",
      "stats.3t": "Vehicle commands",
      "stats.3d": "Closed allowlist with speed limits and confirmation prompts",
      "stats.4v": "0",
      "stats.4t": "Required keys",
      "stats.4d": "Common car controls work out of the box; add a key for free-form chat",

      "demo.eyebrow": "See it work",
      "demo.h2": "One sentence, handled by DiKa",
      "demo.p": "No fixed phrases to memorise. Common commands run locally right away; anything else goes to the agent to plan, call tools and answer in your language.",
      "demo.tab.0": "Car status",
      "demo.tab.1": "Climate (offline)",
      "demo.tab.2": "Navigation",
      "demo.tab.3": "Stats",
      "demo.tab.4": "Automation",
      "demo.tab.5": "Media",
      "demo.you": "You",
      "demo.tabsAria": "Conversation examples",
      "demo.tools": "Tools called",
      "demo.note": "Examples only — the actual answer depends on the model you configure and the car's current state.",

      "flow.eyebrow": "One conversation, three steps",
      "flow.h2": "From speaking to the car answering — without touching the screen",
      "flow.p": "The assistant is on by default. No setup wizard and no master switch. Install it, press the steering-wheel voice key and start talking.",
      "flow.s1t": "Press the steering-wheel voice key",
      "flow.s1d": "On Leopard 3 the stock voice key already works; other models can learn any key in Settings. A draggable \"Listening…\" overlay appears on screen.",
      "flow.s2t": "Local first, then the agent",
      "flow.s2d": "Common vehicle commands run instantly from the local phrase table — no network, no key. Everything else is understood and broken down by the AI agent.",
      "flow.s3t": "It acts, and asks first when it matters",
      "flow.s3d": "The agent can control the car, navigate, play music, build automations and query data. Unlocking, opening the trunk or disabling sentry mode asks Cancel / Run first.",

      "feat.eyebrow": "Core capabilities",
      "feat.h2": "One assistant for the whole head unit",
      "feat.p": "Car voice control, vehicle data, navigation, media and automation behind one conversation.",
      "feat.0t": "Voice AI agent",
      "feat.0d": "30+ tools: live car status, body control, navigation and places, media, automation, trip and charge stats. Multi-turn follow-ups, answered out loud.",
      "feat.1t": "Works offline",
      "feat.1d": "Chinese, English, Russian and Spanish recognised on-device (Chinese defaults to 74 MB, with optional SenseVoice 155 MB); common car commands run offline; neural TTS on-device.",
      "feat.2t": "Speak right after install",
      "feat.2d": "No first-run wizard and no master switch. A fresh install opens in Simplified Chinese straight on the Assistant tab; the Chinese model downloads over Wi-Fi.",
      "feat.3t": "100+ vehicle commands",
      "feat.3d": "Windows and sunroof, climate temperature and fan, seat heating and ventilation, steering and mirror heating, lights, locks, trunk, spoiler, drive modes, wiper service position, HUD, hotspot and screen.",
      "feat.4t": "Navigation and trips",
      "feat.4d": "AMap on the head unit, BYD's built-in map first, with the system map as the fallback: search places, go home or to work, find chargers, check range, and project navigation to the cluster.",
      "feat.5t": "Automation WHEN→THEN",
      "feat.5d": "Parameter triggers → vehicle actions; steering-key triggers, voice-taught phrases and schedules. Create scenes by voice, share and preview rules before importing.",
      "feat.6t": "Car status and data",
      "feat.6d": "Reads real BMS consumption, cell balance, 12V, SoH, trips and charge sessions, detects hybrids automatically; the agent and automations use the same data.",
      "feat.7t": "Safety: do no harm",
      "feat.7d": "No commands for brakes, steering, cruise control, ADAS or airbags. Speed limits (windows 120 km/h, sunroof 80 km/h, unlock 30 km/h) apply to the agent and rules alike.",
      "feat.8t": "Privacy and control",
      "feat.8d": "No key means no cloud. Keys stay in the head unit's local database and go only to the provider you configure; voice logs stay local; disable the stock voice assistant with one toggle.",

      "compare.eyebrow": "Why not the stock assistant",
      "compare.h2": "The stock assistant hears commands. DiKa understands what you want.",
      "compare.p": "Three ways to do the same thing while sitting in the car.",
      "compare.col1": "Common options",
      "compare.col2": "DiKa",
      "compare.r1l": "Stock voice: fixed phrases only, music and windows live in separate places",
      "compare.r1r": "Talk normally: follow-ups, combined actions, 30+ tools",
      "compare.r2l": "Phone / cloud assistants: voice and car data uploaded, account and subscription required",
      "compare.r2r": "ZH/EN/RU/ES recognised on-device, common commands offline; no key, no cloud",
      "compare.r3l": "The screen only displays: range, trips and charges are scattered around",
      "compare.r3r": "Ask in one sentence: status, range, trips, charges, fault codes — and build an automation",

      "req.eyebrow": "Requirements",
      "req.h2": "Check these before installing",
      "req.p": "Built for BYD DiLink head units: Android 10 or newer, arm64.",
      "req.col1": "Item",
      "req.col2": "Requirement",
      "req.r1k": "Head unit",
      "req.r1v": "DiLink 3.0 / 4.0 / 5.0 / 5.1 / 6 (including UI7 firmware)",
      "req.r2k": "OS",
      "req.r2v": "Android 10 (SDK 29) or newer, arm64-v8a",
      "req.r3k": "ADB",
      "req.r3v": "Vehicle read/write and control need wireless ADB; DiLink 3/4 can enable it for free, DiLink 5 needs the engineering menu unlocked",
      "req.r4k": "Network",
      "req.r4v": "Offline car control needs no network; free-form chat, online languages, online voices and model downloads use Wi-Fi",
      "req.r5k": "Storage",
      "req.r5v": "Chinese model ~74 MB (SenseVoice 155 MB optional), plus voice packs and VAD",
      "req.r6k": "Cars",
      "req.r6v": "Verified on Leopard 3; supports Sea Lion 07, Song, Atto 3, Seal, Han and some DM-i / DM-o hybrids",
      "req.note": "On DiLink 5 the firmware locks ADB; the engineering menu is unlocked remotely with the QR code on screen. This is a community procedure, not an official one — read the risks in the guide.",

      "faq.eyebrow": "FAQ",
      "faq.h2": "Things you may want to know first",
      "faq.p": "Detailed options, the command catalogue and troubleshooting steps live in the README on GitHub.",
      "faq.q1": "Is DiKa free?",
      "faq.a1": "Released under the MIT License — free for personal and commercial use. DiKa is a fork of the upstream BYDMate project; thanks to its original author AndyShaman.",
      "faq.q2": "Does it work without internet?",
      "faq.a2": "Yes. Chinese, English, Russian and Spanish speech recognition runs on the head unit, and common vehicle commands run from the local phrase table. Free-form chat, web search, weather, online voices and the other 8 languages need network and a key.",
      "faq.q3": "Do I have to enter an API key?",
      "faq.a3": "No. Windows, climate, seat heating, volume and other common controls work without a key. For free-form chat and online features, open Settings → Assistant → Connection and enter an OpenRouter key, or a custom OpenAI-compatible endpoint such as DeepSeek.",
      "faq.q4": "Is ADB required?",
      "faq.a4": "Vehicle read/write and control depend on wireless ADB: live values, automations, cluster projection, split screen, HUD, blind-spot cameras and voice car control. DiLink 3/4 can be enabled with BydDevelopmentTools; on DiLink 5 ADB is locked and the engineering menu must be unlocked as described in the guide.",
      "faq.q5": "On 2026+ firmware ADB closes after every reboot — what now?",
      "faq.a5": "Open Settings → Service & data → Head unit system and turn on \"Restore ADB after reboot\", keeping the car on Wi-Fi. The app brings ADB back through Android wireless debugging; Android 10 head units do not support this.",
      "faq.q6": "Which cars are supported?",
      "faq.a6": "Verified on Leopard 3. The README lists Sea Lion 07, Song, Atto 3, Seal, Han and some DM-i / DM-o hybrids. Other models are untested — working ADB is a prerequisite.",
      "faq.q7": "Can it control brakes or steering?",
      "faq.a7": "No. DiKa has no commands for brakes, steering, cruise control, driver assistance or airbags. Every car command comes from a closed allowlist and is subject to speed limits and confirmation prompts.",
      "faq.q8": "Does it upload my voice or car data?",
      "faq.a8": "With no key configured it does not go online. Keys are stored only in the head unit's local database and sent only to the provider you configure; voice logs stay on the device and only leave with a log recording you export. Without a key, the only outbound requests are update checks, map tiles and model downloads.",
      "faq.q9": "Will it clash with the stock voice assistant?",
      "faq.a9": "You can turn on \"Disable built-in voice assistant\" under Settings → Assistant → More so the two do not wake together. It is reversible: turn the toggle off and reboot. Turn it off before uninstalling DiKa, or the stock assistant stays disabled.",
      "faq.q10": "Which interface languages are available?",
      "faq.a10": "The app UI ships in Simplified Chinese and English, switched under Settings → Appearance. The assistant's spoken language is a separate setting with 12 options: Chinese, English, Russian and Spanish offline; the other 8 require an OpenRouter key.",
      "faq.q11": "How do I install and update?",
      "faq.a11": "Download the APK from GitHub Releases and copy it to the DiLink unit by USB drive, LAN or adb install. In-app updates are under Settings → App. There is no wizard on first launch — it opens straight on the Assistant tab.",
      "faq.q12": "I pressed the key and nothing happened — what now?",
      "faq.a12": "The Assistant tab is the console: it shows microphone, overlay, steering key, accessibility service, recognition model, voice pack, key and ADB readiness in order. Tap any tile that is not ready to fix it.",

      "dl.eyebrow": "Install",
      "dl.h2": "Put DiKa on your head unit",
      "dl.p": "APKs are distributed through GitHub Releases. There is no first-run wizard — it opens straight on the Assistant tab.",
      "dl.card1.title": "DiKa APK",
      "dl.card1.sub": "Android 10+ · arm64-v8a · DiLink 3.0–6",
      "dl.card1.btn": "Download latest",
      "dl.card1.link": "All releases and changelog",
      "dl.card1.note": "Allow installing apps from unknown sources the first time.",
      "dl.card2.title": "Enable wireless ADB first",
      "dl.card2.sub": "Required for vehicle read/write and control; free to enable on DiLink 3/4, needs the engineering menu on DiLink 5.",
      "dl.card2.btn": "Read the ADB activation guide",
      "dl.card2.link": "Install notes in the README",
      "dl.card2.note": "The DiLink 5 guide is a community procedure — read the risks and alternatives first.",
      "dl.s1t": "Enable wireless ADB",
      "dl.s1d": "On DiLink 3/4 open the BydDevelopmentTools app and switch debugging on; on DiLink 5 unlock the engineering menu following the guide.",
      "dl.s2t": "Install the APK",
      "dl.s2d": "Download the APK from Releases and install it on the head unit via USB, LAN or adb install.",
      "dl.s3t": "Grant permissions and allow debugging",
      "dl.s3d": "On first launch, tap Allow in DiLink's \"Allow ADB debugging\" dialog and tick \"Always allow from this computer\".",
      "dl.s4t": "Join Wi-Fi and start talking",
      "dl.s4d": "The Chinese recognition model downloads automatically. Press the steering-wheel voice key. Add a connection key later for free-form chat.",
      "dl.note": "Firmware from summer 2026 (\"2606\") closes the ADB port on every reboot: turn on \"Restore ADB after reboot\" and stay connected to Wi-Fi.",
      "dl.disclaimer": "Changing head-unit settings and unlocking ADB carries risk — read the guide and judge for yourself. DiKa offers no ADB unlocking service.",

      "cta.h2": "The car is already parked downstairs",
      "cta.p": "Leave the rest to DiKa: press the steering-wheel voice key and just talk.",
      "cta.btn1": "Download DiKa",
      "cta.btn2": "Star on GitHub",

      "footer.tag": "The voice AI agent for BYD DiLink",
      "footer.col1": "Product",
      "footer.col2": "Resources",
      "footer.col3": "License",
      "footer.lic2": "Third-party notices",
      "footer.lic3": "ADB activation guide",
      "footer.copy": "© 2026 Harrison Yuan. DiKa is a fork of BYDMate; thanks to its original author AndyShaman.",
      "footer.note": "The license covers the software only. Read the safety notes and assess the risks before using vehicle control or head-unit modification features."
    }
  };

  var DEMOS = {
    zh: [
      {
        badge: "智能体 · 实时车况",
        user: "还剩多少电？续航还有多少？",
        agent: "当前电量 76%，表显续航 412 公里；电池温度 24°C，12V 电压 13.8V，一切正常。",
        tools: ["get_vehicle_state", "get_car_health"]
      },
      {
        badge: "本地快捷指令 · 无需联网",
        user: "打开主驾座椅加热，空调调到 23 度",
        agent: "主驾座椅加热已打开到 2 档，空调温度已设为 23°C。",
        tools: ["vehicle_control"]
      },
      {
        badge: "智能体 · 导航与续航",
        user: "导航回家，顺便看看电量够不够",
        agent: "已规划回家的路线，全程 18 公里，预计 24 分钟；到达后剩余电量约 62%，够用。",
        tools: ["navigate_to", "range_to_destination"]
      },
      {
        badge: "智能体 · 行程与充电",
        user: "这个月开了多少公里？平均能耗多少？",
        agent: "本月已记录 12 趟行程，共 386 公里，平均能耗 14.8 kWh/100km。",
        tools: ["query_trips", "get_stats_summary"]
      },
      {
        badge: "智能体 · 创建自动化",
        user: "创建一个场景：到家的时候打开车窗",
        agent: "已创建「到家开窗」：当位置到达“家”时打开全部车窗。涉及车辆动作的规则会先询问再执行。",
        tools: ["create_automation"]
      },
      {
        badge: "智能体 · 媒体与音量",
        user: "来点爵士，声音小一点",
        agent: "正在播放爵士乐，媒体音量已调低到 4 档。",
        tools: ["play_music", "media_volume"]
      }
    ],
    en: [
      {
        badge: "Agent · live car status",
        user: "How much charge is left? What's my range?",
        agent: "Battery is 76%, 412 km shown on the cluster; battery temperature 24°C, 12V at 13.8V — all normal.",
        tools: ["get_vehicle_state", "get_car_health"]
      },
      {
        badge: "Local quick command · no internet",
        user: "Turn on driver seat heating and set climate to 23°C",
        agent: "Driver seat heating is on at level 2, climate is set to 23°C.",
        tools: ["vehicle_control"]
      },
      {
        badge: "Agent · navigation and range",
        user: "Navigate home, and check whether I have enough charge",
        agent: "Route home planned: 18 km, about 24 minutes. You will arrive with roughly 62% battery — plenty.",
        tools: ["navigate_to", "range_to_destination"]
      },
      {
        badge: "Agent · trips and charging",
        user: "How far did I drive this month? What's my average consumption?",
        agent: "12 trips recorded this month, 386 km in total, averaging 14.8 kWh/100km.",
        tools: ["query_trips", "get_stats_summary"]
      },
      {
        badge: "Agent · create automation",
        user: "Create a scene: open the windows when I arrive home",
        agent: "Created \"Windows home\": when location reaches Home, open all windows. Rules with vehicle actions ask before running.",
        tools: ["create_automation"]
      },
      {
        badge: "Agent · media and volume",
        user: "Play some jazz, a bit quieter",
        agent: "Playing jazz; media volume lowered to level 4.",
        tools: ["play_music", "media_volume"]
      }
    ]
  };

  var state = {
    lang: "zh",
    demo: 0
  };

  function t(key) {
    var table = I18N[state.lang] || I18N.zh;
    return Object.prototype.hasOwnProperty.call(table, key) ? table[key] : (I18N.zh[key] || key);
  }

  function setMeta(selector, content) {
    var el = document.querySelector(selector);
    if (el) el.setAttribute("content", content);
  }

  function el(tag, className, text) {
    var node = document.createElement(tag);
    if (className) node.className = className;
    if (text != null) node.textContent = text;
    return node;
  }

  function renderDemo() {
    var stage = document.getElementById("demo-stage");
    if (!stage) return;
    var list = DEMOS[state.lang] || DEMOS.zh;
    var demo = list[state.demo] || list[0];
    if (!demo) return;

    stage.textContent = "";

    var panel = el("div", "demo-panel");
    var meta = el("div", "demo-meta");
    meta.appendChild(el("span", "demo-badge", demo.badge));
    panel.appendChild(meta);

    var chat = el("div", "demo-chat");

    var userBubble = el("div", "bubble user");
    userBubble.appendChild(el("span", "bubble-label", t("demo.you")));
    userBubble.appendChild(el("span", "", demo.user));
    chat.appendChild(userBubble);

    var agentBubble = el("div", "bubble agent");
    agentBubble.appendChild(el("span", "bubble-label", "DiKa"));
    agentBubble.appendChild(el("span", "", demo.agent));
    chat.appendChild(agentBubble);

    panel.appendChild(chat);

    var toolRow = el("div", "demo-toolrow");
    toolRow.appendChild(el("span", "", t("demo.tools")));
    demo.tools.forEach(function (tool) {
      toolRow.appendChild(el("span", "chip", tool));
    });
    panel.appendChild(toolRow);

    stage.appendChild(panel);
  }

  function applyLanguage(lang) {
    state.lang = lang === "en" ? "en" : "zh";
    document.documentElement.lang = state.lang === "zh" ? "zh-CN" : "en";

    if (state.lang === "zh") {
      try {
        window.localStorage.setItem(STORAGE_KEY, "zh");
      } catch (e) { /* storage may be unavailable */ }
    } else {
      try {
        window.localStorage.setItem(STORAGE_KEY, "en");
      } catch (e) { /* storage may be unavailable */ }
    }

    document.title = t("meta.title");
    setMeta('meta[name="description"]', t("meta.description"));
    setMeta('meta[property="og:title"]', t("meta.ogTitle"));
    setMeta('meta[property="og:description"]', t("meta.ogDesc"));
    setMeta('meta[name="twitter:title"]', t("meta.twitterTitle"));
    setMeta('meta[name="twitter:description"]', t("meta.twitterDesc"));

    var nodes = document.querySelectorAll("[data-i18n]");
    for (var i = 0; i < nodes.length; i++) {
      var key = nodes[i].getAttribute("data-i18n");
      var value = t(key);
      if (value != null) nodes[i].textContent = value;
    }

    var ariaNodes = document.querySelectorAll("[data-i18n-aria]");
    for (var j = 0; j < ariaNodes.length; j++) {
      var ariaKey = ariaNodes[j].getAttribute("data-i18n-aria");
      ariaNodes[j].setAttribute("aria-label", t(ariaKey));
    }

    var langLabel = document.getElementById("lang-label");
    var langButton = document.getElementById("lang-toggle");
    if (langLabel) langLabel.textContent = state.lang === "zh" ? "EN" : "中文";
    if (langButton) {
      var aria = t("lang.switchAria");
      langButton.setAttribute("aria-label", aria);
      langButton.setAttribute("title", aria);
    }

    renderDemo();
  }

  function revealInViewport(nodes) {
    var vh = window.innerHeight || document.documentElement.clientHeight || 0;
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i];
      if (el.classList.contains("in")) continue;
      var rect = el.getBoundingClientRect();
      if (rect.top < vh * 0.96 && rect.bottom > 0) el.classList.add("in");
    }
  }

  function init() {
    document.documentElement.classList.add("js");

    var stored = null;
    try {
      stored = window.localStorage.getItem(STORAGE_KEY);
    } catch (e) { /* ignore */ }
    state.lang = stored === "en" ? "en" : "zh";
    applyLanguage(state.lang);

    var langButton = document.getElementById("lang-toggle");
    if (langButton) {
      langButton.addEventListener("click", function () {
        applyLanguage(state.lang === "zh" ? "en" : "zh");
      });
    }

    var tabs = document.querySelectorAll(".demo-tab");
    for (var i = 0; i < tabs.length; i++) {
      tabs[i].addEventListener("click", function () {
        var index = parseInt(this.getAttribute("data-demo"), 10);
        if (isNaN(index)) return;
        state.demo = index;
        for (var k = 0; k < tabs.length; k++) {
          var active = tabs[k] === this;
          tabs[k].classList.toggle("active", active);
          tabs[k].setAttribute("aria-selected", active ? "true" : "false");
        }
        renderDemo();
      });
    }

    var header = document.getElementById("site-header");
    function onScroll() {
      if (header) header.classList.toggle("scrolled", window.scrollY > 10);
    }
    window.addEventListener("scroll", onScroll, { passive: true });
    onScroll();

    var revealNodes = document.querySelectorAll(".reveal");
    if ("IntersectionObserver" in window) {
      var parentCounts = new Map();
      for (var r = 0; r < revealNodes.length; r++) {
        var node = revealNodes[r];
        var parent = node.parentElement;
        var idx = parentCounts.get(parent) || 0;
        parentCounts.set(parent, idx + 1);
        node.style.transitionDelay = Math.min(idx, 5) * 55 + "ms";
      }
      var observer = new IntersectionObserver(function (entries) {
        entries.forEach(function (entry) {
          if (entry.isIntersecting) {
            entry.target.classList.add("in");
            observer.unobserve(entry.target);
          }
        });
      }, { threshold: 0.12, rootMargin: "0px 0px -40px 0px" });
      for (var m = 0; m < revealNodes.length; m++) {
        observer.observe(revealNodes[m]);
      }
      revealInViewport(revealNodes);
      window.requestAnimationFrame(function () {
        revealInViewport(revealNodes);
      });
      // Scroll fallback: covers anchor jumps and browsers whose observer callbacks wait
      // for a frame that never arrives (headless, power saving).
      var revealTick = 0;
      function revealOnScroll() {
        if (revealTick) return;
        revealTick = window.requestAnimationFrame(function () {
          revealTick = 0;
          revealInViewport(revealNodes);
        });
      }
      window.addEventListener("scroll", revealOnScroll, { passive: true });
      window.addEventListener("resize", revealOnScroll, { passive: true });
      window.setTimeout(revealOnScroll, 150);
      window.addEventListener("load", revealOnScroll, { once: true });
    } else {
      for (var n = 0; n < revealNodes.length; n++) revealNodes[n].classList.add("in");
    }
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
})();

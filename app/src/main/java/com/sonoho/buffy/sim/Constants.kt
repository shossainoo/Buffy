package com.sonoho.buffy.sim

/**
 * Verbatim physics, animation, UI, SVG, sensor, and audio DSP constants
 * audited from Buffy.html and the project specification.
 */
object Constants {
    // Core Physics & World
    const val G = 1350f
    const val V_NORMAL = 760f
    const val V_REDUCED = 460f
    const val BALL_G = 1260f
    const val BASE_BR = 19f
    const val AUTO_SLEEP_SEC = 10f
    const val FLOOR_Y = 224f
    const val MAX_DT = 0.033f
    const val SVG_VIEWBOX_SIZE = 240f
    const val BUFFY_CENTER_X = 120f
    const val BUFFY_CENTER_Y = 134f
    const val BUFFY_BODY_HALF_W = 68f
    const val BUFFY_BODY_HALF_H = 74f
    const val BUFFY_BODY_HALF_W_EXACT = 72f
    const val BUFFY_BODY_CORNER_RADIUS = 40f
    const val BUFFY_CORE_HALF_W = BUFFY_BODY_HALF_W_EXACT - BUFFY_BODY_CORNER_RADIUS // 32f
    const val BUFFY_CORE_HALF_H = BUFFY_BODY_HALF_H - BUFFY_BODY_CORNER_RADIUS // 34f
    const val BUFFY_MIN_SEP_Y = 128f
    const val PHYSICS_SUBSTEPS = 3
    const val BALL_RESTITUTION_FLOOR = 0.72f
    const val BALL_RESTITUTION_CEIL = 0.62f
    const val BALL_RESTITUTION_WALL = 0.76f
    const val BALL_RESTITUTION_BUFFY = 0.74f
    const val BALL_SURFACE_FRICTION = 0.28f
    const val BALL_QUAD_AIR_DRAG = 0.00045f
    const val BUFFY_MASS_RATIO_BASE = 4.5f
    const val DROP_SAFE_RATIO = 0.35f
    const val DROP_HURT_RATIO = 0.60f
    const val DROP_HURT_SPEED = 600f

    // Sizes & Storage
    const val STORAGE_KEY_SIZES = "buffy_sz_v2"
    const val LEGACY_DEFAULT_BUFFY_PX = 60
    const val DEFAULT_BUFFY_PX = 200
    const val MIN_BUFFY_PX = 40
    const val MAX_BUFFY_PX = 250
    const val BUFFY_STEP_PX = 5
    const val DEFAULT_BALL_PCT = 100
    const val MIN_BALL_PCT = 60
    const val MAX_BALL_PCT = 170
    const val BALL_STEP_PCT = 5

    // Spring Parameters
    const val SPRING_K_NORMAL = 140f
    const val SPRING_K_REDUCED = 110f
    const val SPRING_D_MAIN = 20f
    const val SPRING_K_KICK = 220f
    const val SPRING_D_KICK = 16f
    const val SPRING_K_BOW = 130f
    const val SPRING_D_BOW = 11f
    const val SPRING_K_BALL_SQ = 320f
    const val SPRING_D_BALL_SQ = 18f
    const val SPRING_K_MOUTH_TALK = 320f
    const val SPRING_D_MOUTH_TALK = 22f
    const val SPRING_K_MOUTH_IDLE = 260f
    const val SPRING_D_MOUTH_IDLE = 20f

    // Sensors
    const val TILT_HIGH_DEG = 45f
    const val TILT_LOW_DEG = 18f
    const val TILT_HOLD_SEC = 0.28
    const val TILT_NORM_MAX_DEG = 65f
    const val SENSOR_COOLDOWN_SEC = 0.7
    const val ORIENT_DEBOUNCE_MS = 80L
    const val TOUCH_GUARD_MS = 350L
    const val SHAKE_THRESHOLD_MS2 = 13.5f
    const val SHAKE_MIN_PEAK_GAP_MS = 90L
    const val SHAKE_PEAK_WINDOW_MS = 500L
    const val SHAKE_REQUIRED_PEAKS = 3
    const val SHAKE_COOLDOWN_MS = 1800L
    const val SHAKE_GRAVITY_ALPHA = 0.85f
    const val RAD_TO_DEG = 57.2958f

    // Audio DSP & Voice Parameters (Section 0 & 6)
    const val PITCH_RATIO = 1.35f
    const val RING_MOD_HZ = 60f
    const val SFX_GAIN = 3.0f
    const val SFX_PEAK_CLAMP = 0.5f

    const val AUDIO_SAMPLE_RATE = 44100
    const val AUDIO_FRAME_MS = 20
    const val AUDIO_FRAME_SAMPLES = (AUDIO_SAMPLE_RATE * AUDIO_FRAME_MS) / 1000 // 882
    const val VAD_NOISE_FLOOR_MS = 300
    const val VAD_MIN_RMS = 0.0105f
    const val VAD_FLOOR_MULTIPLIER = 3.0f
    const val VAD_START_HOLD_MS = 60
    const val VAD_PRE_ROLL_MS = 250
    const val VAD_SILENCE_END_SEC = 1.05f
    const val VAD_EARLY_IGNORE_MS = 700
    const val VOICE_BEEP_WAIT_MS = 240L
    const val VAD_LISTEN_TIMEOUT_SEC = 60.0f
    const val VOICE_INACTIVITY_TIMEOUT_MS = 60_000L
    const val VAD_HARD_CAP_MS = 8000
    const val VAD_MIN_UTTERANCE_MS = 180
    const val VOICE_TARGET_DBFS = -3.0f
    const val VOICE_RING_MOD_WET = 0.06f
    const val VOICE_CRUSH_WET = 0.0f
    const val VOICE_HP_HZ = 80f
    const val VOICE_BP_LOW_HZ = 120f
    const val VOICE_BP_HIGH_HZ = 7500f
    const val VOICE_CHIRP_MS = 45
    const val VOICE_CHIRP_F0_HZ = 700f
    const val VOICE_CHIRP_F1_HZ = 1100f

    // Mouth & Vocal Lip-sync Physics
    const val VOICE_MUTED_ANIM_SEC = 1.8f
    const val SYLLABLE_PULSE_THRESH = 0.35f
    const val SYLLABLE_PULSE_MIN_GAP_SEC = 0.16f
    const val VOCAL_HOP_THRESH = 0.62f
    const val VOCAL_HOP_PROB = 0.45f
    const val VOCAL_HOP_VY = -170f

    // Verbatim Dialogue Lists
    val POKE_MESSAGES = listOf(
        "হিহি, সুড়সুড়ি লাগে!",
        "Hehe, that tickles!",
        "আরেকবার!",
        "ইয়াহুউ! 🎉"
    )

    val IDLE_MESSAGES = listOf(
        "হাই! আমি Buffy 👋",
        "আমাকে ট্যাপ করো!",
        "কী করছো?",
        "Need a hand? I’m right here."
    )

    val KICK_MESSAGES = listOf(
        "গোল! ⚽",
        "দারুণ শট! ⚽",
        "আবার কিক! ✨",
        "হেই, বলটা ধরো!"
    )

    val BUFFY_TALK_MESSAGES = listOf(
        "বিপ-বুপ! বা-বা-বিপ! 🤖",
        "বুপ-বুপি! হি-হি-বিপ! 🎶",
        "পিপ-পুপ! বু-ফি খুশি! ✨",
        "বা-বিপ-বুপ! টা-টা-পিপ! 🤖",
        "বুপ-বা! আ-বা-বিপ-বুপ! 💫"
    )

    // Verbatim Speech Bubble Strings
    const val MSG_INITIAL = "হাই! আমি Buffy 👋 আমাকে ট্যাপ করো!"
    const val MSG_SLEEP_DEFAULT = "zzz… শুভ রাত্রি 🌙"
    const val MSG_SLEEP_AUTO = "zzz… ঘুমিয়ে পড়লাম 🌙"
    const val MSG_SLEEP_RESUME = "zzz… আবার ঘুম 🌙"
    const val MSG_WAKE = "ভালো ঘুম হলো! 😄"
    const val MSG_JUMP = "বুইং! 🦘"
    const val MSG_DANCE = "চলো নাচি! 🎵"
    const val MSG_WAVE = "হাই হাই! 👋"
    const val MSG_FOOTBALL_START = "চলো ফুটবল খেলি! ⚽"
    const val MSG_FOOTBALL_IDLE = "ফুটবল খেলছি! ⚽"
    const val MSG_FOOTBALL_END = "খেলা শেষ! দারুণ হলো 😄"
    const val MSG_DUAL_START = "ডুয়াল ম্যাচ শুরু! দুজনে মিলে খেলছি 🎀⚽"
    const val MSG_DUAL_END = "সিঙ্গেল ম্যাচ চলছে! ⚽"
    const val MSG_DUAL_BUMP = "ধাক্কা লাগলো! বল ধরো! 🏃⚽"
    const val MSG_HARD_SHOT = "জোরে শট! ⚽🔥"
    const val MSG_SOFT_PASS = "হালকা পাস! ⚽"
    const val MSG_MUTE_OFF = "শব্দ বন্ধ। Sound off. 🔇"
    const val MSG_MUTE_ON = "শব্দ চালু। Sound on. 🔊"
    const val MSG_TUMBLE_LAND = "ওহো! কাত হয়ে গেলাম! 😮"
    const val MSG_TUMBLE_UPRIGHT = "সোজা হচ্ছি! 😮"
    const val MSG_TUMBLE_RECOVER = "উফ! ঠিক আছি 😄"
    const val MSG_CONFUSED = "উফ! মাথা ঘুরছে 😵‍💫"
    const val MSG_FLYING = "উড়ে যাচ্ছি! ✈️"
    const val MSG_CRASH = "ধপাস! পড়ে গেলাম 😵"
    const val MSG_GYRO_LIVE = "জাইরোস্কোপ চালু! ফোন কাত করে দেখো 📱"
    const val MSG_GYRO_ENABLED = "সেন্সর চালু করা হয়েছে! ফোন কাত করে দেখো 📱"
    const val MSG_GYRO_OFF = "জাইরোস্কোপ বন্ধ। Gyro off. 📴"
    const val MSG_GYRO_DENIED = "সেন্সর অনুমতি পাওয়া যায়নি।"
    const val MSG_LISTENING = "শুনছি… কিছু বলো! 🎙️"
    const val MSG_ECHO_SPEAKING = "শুনলাম! এবার আমি বলি 🤖"
    const val MSG_VOICE_TIMEOUT = "১ মিনিট কোনো শব্দ না পেয়ে ভয়েস বন্ধ হলো 🎙️"
    const val MSG_VOICE_OFF = "ভয়েস মোড বন্ধ হলো 🎙️"
    const val MSG_MIC_DENIED = "মাইক অনুমতি ছাড়া শুনতে পারবো না 🎙️"
    const val MSG_VOLUME_ZERO = "ভলিউম বাড়াও 🔊"
    const val MSG_AUDIO_ZERO_INPUT = "মাইক্রোফোন থেকে কোনো শব্দ আসছে না 🎙️"

    // Verbatim SVG Path Strings from Buffy.html
    const val PATH_TAIL = "M188 94 q15 4 9 16"
    const val PATH_EYE_HAPPY = "M68 139 Q80 125 92 139 M148 139 Q160 125 172 139"
    const val PATH_EYE_SLEEP = "M68 138 Q80 147 92 138 M148 138 Q160 147 172 138"
    const val PATH_EYE_BLINK = "M68 139 L92 139 M148 139 L172 139"
    const val PATH_MOUTH_SMILE = "M107 152 Q120 163 133 152"
    const val PATH_MOUTH_OPEN_O = "M106 150 Q120 174 134 150Z"
    const val PATH_MOUTH_SLEEP_Z = "M114 155 Q120 158 126 155"
    const val PATH_MOUTH_DIZZY_WAVY = "M104 156 Q112 148 120 156 Q128 164 136 156"

    const val PATH_RIBBON_TAIL_L = "M115 62 Q103 77 95 83 Q106 82 117 69Z"
    const val PATH_RIBBON_TAIL_R = "M125 62 Q137 77 145 83 Q134 82 123 69Z"
    const val PATH_RIBBON_LOOP_L = "M118 60 C100 40 82 48 88 64 C93 74 109 68 118 62Z"
    const val PATH_RIBBON_LOOP_R = "M122 60 C140 40 158 48 152 64 C147 74 131 68 122 62Z"

    const val PATH_BALL_PENTAGON = "M0 -7.5 L7.1 -2.3 L4.4 6.1 L-4.4 6.1 L-7.1 -2.3 Z"
    const val PATH_BALL_SEAMS =
        "M0 -7.5 L0 -19 M7.1 -2.3 L17.8 -6.2 M4.4 6.1 L11.5 15.8 M-4.4 6.1 L-11.5 15.8 M-7.1 -2.3 L-17.8 -6.2"
    const val PATH_BALL_PATCH_TOP = "M-4 -19 L4 -19 L2 -14 L-2 -14 Z"
    const val PATH_BALL_PATCH_UR = "M15 -12 L19 -4 L14 -2 L12 -7 Z"
    const val PATH_BALL_PATCH_UL = "M-15 -12 L-19 -4 L-14 -2 L-12 -7 Z"
    const val PATH_BALL_PATCH_LR = "M9 17 L16 11 L12 8 L7 12 Z"
    const val PATH_BALL_PATCH_LL = "M-9 17 L-16 11 L-12 8 L-7 12 Z"
}

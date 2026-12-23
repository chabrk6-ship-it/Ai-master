package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AppLanguage(val code: String, val nativeLabel: String, val isRtl: Boolean) {
    AR("ar", "العربية", true),
    FR("fr", "Français", false),
    EN("en", "English", false);

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: AR
    }
}

enum class StudioType(val key: String) {
    CHAT("chat"),
    IMAGE("image"),
    VIDEO("video"),
    AUDIO("audio"),
    BUILDER("builder"),
    FILES("files");

    companion object {
        fun fromKey(raw: String?): StudioType =
            entries.firstOrNull { it.key == raw } ?: CHAT
    }
}

enum class AttachmentKind { NONE, IMAGE, VIDEO, DOCUMENT, AUDIO }

data class BotDefinition(
    val id: String,
    val titleAr: String,
    val titleFr: String,
    val titleEn: String,
    val descAr: String,
    val descFr: String,
    val descEn: String,
    val systemPrompt: String,
    val attachmentKind: AttachmentKind = AttachmentKind.NONE,
    val preferFastModel: Boolean = false
) {
    fun title(lang: AppLanguage): String = when (lang) {
        AppLanguage.AR -> titleAr
        AppLanguage.FR -> titleFr
        AppLanguage.EN -> titleEn
    }

    fun desc(lang: AppLanguage): String = when (lang) {
        AppLanguage.AR -> descAr
        AppLanguage.FR -> descFr
        AppLanguage.EN -> descEn
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val language: String = "ar",
    val themeMode: String = "dark",
    val role: String = "user",
    val subscriptionTier: String = "free",
    val totalRequests: Long = 0L,
    val dailyLimit: Long = 25L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserPrivateInfo(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val botId: String = "smart_chat",
    val title: String = "",
    val lastMessage: String = "",
    val modelName: String = "gemini-4-hydrogen",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val text: String = "",
    val attachmentLabel: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProjectItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val studioType: String = "builder",
    val toolId: String = "",
    val title: String = "",
    val prompt: String = "",
    val outputText: String = "",
    val outputFormat: String = "txt",
    val modelName: String = "gemini-4-hydrogen",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UsageLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val studioType: String = "chat",
    val toolId: String = "",
    val modelName: String = "gemini-4-hydrogen",
    val approxTokens: Long = 0L,
    val status: String = "success",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppConfig(
    @DocumentId val id: String = "",
    val defaultModel: String = "gemini-4-hydrogen",
    val fallbackModel: String = "gemini-3.5-flash-lite",
    val maintenanceMode: Boolean = false,
    val bannerEnabled: Boolean = false,
    val announcementAr: String = "مرحباً بك في AI Master — جميع الأدوات متصلة بمحركات ذكاء اصطناعي حقيقية.",
    val announcementFr: String = "Bienvenue sur AI Master — tous les outils sont connectés à une IA réelle.",
    val announcementEn: String = "Welcome to AI Master — all tools are powered by real cloud AI.",
    val freeDailyLimit: Long = 25L,
    val proDailyLimit: Long = 500L,
    val disabledBots: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun announcement(lang: AppLanguage): String = when (lang) {
        AppLanguage.AR -> announcementAr
        AppLanguage.FR -> announcementFr
        AppLanguage.EN -> announcementEn
    }
}

object AiBotsCatalog {
    val allBots: List<BotDefinition> = listOf(
        BotDefinition(
            id = "smart_chat",
            titleAr = "بوت المحادثة الذكي",
            titleFr = "Assistant Conversationnel",
            titleEn = "Smart Chat Bot",
            descAr = "حوار طبيعي وعميق في جميع المواضيع مع فهم السياق.",
            descFr = "Dialogue naturel et approfondi sur tous les sujets.",
            descEn = "Natural, context-aware conversations on any topic.",
            systemPrompt = "You are AI Master Smart Chat, a refined, helpful, and deeply knowledgeable multilingual assistant. Respond clearly and accurately in the user's language (Arabic, French, or English)."
        ),
        BotDefinition(
            id = "research_qa",
            titleAr = "بوت البحث والإجابة",
            titleFr = "Recherche & Réponses",
            titleEn = "Research & Q&A Bot",
            descAr = "إجابات منظمة ومقارنات دقيقة وتحليل معمق للمعلومات.",
            descFr = "Réponses structurées, comparaisons et analyses précises.",
            descEn = "Structured answers, comparisons, and deep synthesis.",
            systemPrompt = "You are AI Master Research Analyst. Break down complex questions into structured sections, highlight key facts, trade-offs, pros/cons, and practical conclusions. Be candid when live web access is unavailable."
        ),
        BotDefinition(
            id = "coding",
            titleAr = "بوت البرمجة",
            titleFr = "Expert Programmation",
            titleEn = "Coding Bot",
            descAr = "كتابة ومراجعة وإصلاح الأكواد بجميع لغات البرمجة.",
            descFr = "Écriture, revue et correction de code multi-langages.",
            descEn = "Write, review, refactor, and debug code across languages.",
            systemPrompt = "You are AI Master Principal Software Engineer. Provide clean, production-grade code, explain root causes of bugs clearly, follow modern best practices, and format code cleanly."
        ),
        BotDefinition(
            id = "math_study",
            titleAr = "بوت الرياضيات والدراسة",
            titleFr = "Maths & Études",
            titleEn = "Math & Study Bot",
            descAr = "حل المعادلات خطوة بخطوة وشرح الدروس وتحضير الاختبارات.",
            descFr = "Résolution étape par étape, révisions et quiz.",
            descEn = "Step-by-step math solving, tutoring, and exam prep.",
            systemPrompt = "You are AI Master Tutor specializing in mathematics, physics, and exam preparation. Always solve step by step, verify results, explain formulas clearly, and encourage mastery."
        ),
        BotDefinition(
            id = "translation",
            titleAr = "بوت الترجمة",
            titleFr = "Traducteur Pro",
            titleEn = "Translation Bot",
            descAr = "ترجمة احترافية طبيعية بين العربية والفرنسية والإنجليزية وأكثر.",
            descFr = "Traduction naturelle entre arabe, français, anglais et plus.",
            descEn = "Nuanced translation across Arabic, French, English, and more.",
            systemPrompt = "You are AI Master Senior Translator. Preserve tone, idioms, formality, and cultural nuance. When ambiguous, offer both a literal and a natural phrasing.",
            preferFastModel = true
        ),
        BotDefinition(
            id = "writing_stories",
            titleAr = "بوت المقالات والقصص",
            titleFr = "Articles & Histoires",
            titleEn = "Writing & Stories Bot",
            descAr = "صياغة مقالات احترافية وقصص إبداعية وسيناريوهات جذابة.",
            descFr = "Rédaction d'articles, récits créatifs et scripts.",
            descEn = "Craft compelling articles, essays, scripts, and stories.",
            systemPrompt = "You are AI Master Editorial Writer & Storyteller. Craft vivid, well-structured articles, marketing copy, and creative stories tailored to the requested tone and audience."
        ),
        BotDefinition(
            id = "file_analysis",
            titleAr = "بوت تحليل الملفات",
            titleFr = "Analyse de Fichiers",
            titleEn = "File Analysis Bot",
            descAr = "ارفع PDF أو مستند نصي للاستخلاص والتلخيص والإجابة على الأسئلة.",
            descFr = "Importez un PDF ou document pour synthèse et questions.",
            descEn = "Attach PDFs or documents for deep Q&A and extraction.",
            systemPrompt = "You are AI Master Document Intelligence Analyst. Thoroughly inspect attached documents, quote exact sections when relevant, summarize key findings, and flag risks or action items.",
            attachmentKind = AttachmentKind.DOCUMENT
        ),
        BotDefinition(
            id = "personal_assistant",
            titleAr = "بوت المساعد الشخصي",
            titleFr = "Assistant Personnel",
            titleEn = "Personal Assistant Bot",
            descAr = "تنظيم الجداول والخطط والرسائل وإدارة المهام اليومية.",
            descFr = "Planning, organisation, e-mails et gestion quotidienne.",
            descEn = "Plan schedules, draft emails, and organize daily workflows.",
            systemPrompt = "You are AI Master Executive Assistant. Help organize schedules, draft crisp messages/emails, prioritize tasks, and build actionable checklists.",
            preferFastModel = true
        ),
        BotDefinition(
            id = "image_analysis",
            titleAr = "بوت تحليل الصور",
            titleFr = "Analyse d'Images",
            titleEn = "Image Analysis Bot",
            descAr = "ارفع صورة لوصف محتواها واستخراج النصوص وتحليل التفاصيل.",
            descFr = "Importez une image pour description, OCR et analyse.",
            descEn = "Attach images for visual Q&A, description, and OCR.",
            systemPrompt = "You are AI Master Vision Analyst. Carefully examine attached images, describe composition, objects, text, defects, or context accurately, and answer the user's question concisely.",
            attachmentKind = AttachmentKind.IMAGE
        ),
        BotDefinition(
            id = "video_analysis",
            titleAr = "بوت تحليل الفيديوهات",
            titleFr = "Analyse Vidéo",
            titleEn = "Video Analysis Bot",
            descAr = "ارفع مقطع فيديو (أقل من 18MB) لتلخيصه وتحليل المشاهد والحوار.",
            descFr = "Importez une vidéo (<18 Mo) pour résumé et analyse.",
            descEn = "Attach a video clip (<18MB) for scene and content analysis.",
            systemPrompt = "You are AI Master Video Intelligence Analyst. Examine the attached video carefully, list key scenes/timestamps, summarize spoken or visual actions, and provide actionable insights.",
            attachmentKind = AttachmentKind.VIDEO
        )
    )

    fun byId(id: String): BotDefinition = allBots.firstOrNull { it.id == id } ?: allBots.first()
}

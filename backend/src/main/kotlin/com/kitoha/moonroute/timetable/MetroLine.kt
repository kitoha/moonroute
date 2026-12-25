package com.kitoha.moonroute.timetable

enum class MetroLine(val label: String, val supported: Boolean = true) {
    LINE_1("1호선"),
    LINE_2("2호선"),
    LINE_3("3호선"),
    LINE_4("4호선"),
    LINE_5("5호선"),
    LINE_6("6호선"),
    LINE_7("7호선"),
    LINE_8("8호선"),
    LINE_9("9호선"),
    SUIN_BUNDANG("수인분당선"),
    GYEONGCHUN("경춘선"),
    SEOHAE("서해선"),
    GYEONGGANG("경강선"),
    SHINBUNDANG("신분당선"),
    AIRPORT("공항철도"),
    INCHEON_1("인천1호선"),
    GIMPO_GOLD("김포골드라인"),
    SILLIM("신림선"),
    UI_SINSEOL("우이신설선"),
    UIJEONGBU("의정부경전철"),
    GYEONGUI_JUNGANG("경의중앙선", supported = false),
    INCHEON_2("인천2호선", supported = false),
    EVERLINE("에버라인", supported = false),
    ;

    companion object {
        fun ofLabel(label: String): MetroLine? = entries.find { it.label == label }
    }
}

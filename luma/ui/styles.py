"""Minimal dark-slate QSS theme for the Luma desktop dashboard."""

APP_STYLESHEET = """
QMainWindow, QWidget#CentralWidget {
    background-color: #0F172A;
    color: #F8FAFC;
    font-family: "Segoe UI", "Inter", sans-serif;
}

QLabel#AppTitle {
    font-size: 24px;
    font-weight: 700;
    color: #F8FAFC;
    letter-spacing: -0.5px;
}

QLabel#AppSubtitle {
    font-size: 13px;
    color: #94A3B8;
}

QLabel#StatusBadge {
    font-size: 12px;
    font-weight: 600;
    padding: 5px 12px;
    border-radius: 12px;
    background-color: #1E293B;
    color: #CBD5E1;
    border: 1px solid #334155;
}

QLabel#StatusBadge[state="monitoring"] {
    background-color: #052E16;
    color: #4ADE80;
    border: 1px solid #166534;
}

QLabel#StatusBadge[state="face_not_detected"] {
    background-color: #422006;
    color: #FBBF24;
    border: 1px solid #92400E;
}

QLabel#StatusBadge[state="starting"] {
    background-color: #0C4A6E;
    color: #7DD3FC;
    border: 1px solid #0369A1;
}

QLabel#StatusBadge[state="error"] {
    background-color: #450A0A;
    color: #FCA5A5;
    border: 1px solid #991B1B;
}

QFrame#PreviewCard, QFrame#MetricCard {
    background-color: #1E293B;
    border: 1px solid #334155;
    border-radius: 12px;
}

QLabel#PreviewCanvas {
    background-color: #0B1220;
    border: 1px solid #293548;
    border-radius: 8px;
    color: #64748B;
    font-size: 14px;
}

QLabel#CameraDot {
    min-width: 10px;
    max-width: 10px;
    min-height: 10px;
    max-height: 10px;
    border-radius: 5px;
    background-color: #64748B;
}

QLabel#CameraDot[state="active"] {
    background-color: #22C55E;
}

QLabel#CameraDot[state="connecting"] {
    background-color: #38BDF8;
}

QLabel#CameraDot[state="unavailable"], QLabel#CameraDot[state="error"] {
    background-color: #EF4444;
}

QLabel#CameraStatusText {
    font-size: 12px;
    color: #CBD5E1;
}

QLabel#StatusMessage {
    font-size: 12px;
    color: #94A3B8;
}

QLabel#MetricLabel {
    font-size: 12px;
    font-weight: 600;
    color: #94A3B8;
    letter-spacing: 0.4px;
}

QLabel#MetricValue {
    font-size: 32px;
    font-weight: 700;
    color: #F8FAFC;
}

QLabel#MetricValueSecondary {
    font-size: 26px;
    font-weight: 700;
    color: #F8FAFC;
}

QLabel#MetricHint {
    font-size: 12px;
    color: #64748B;
}

QLabel#PrivacyNote {
    font-size: 11px;
    color: #64748B;
    padding-top: 2px;
}

QProgressBar#BlinkTimerBar {
    background-color: #0F172A;
    border: none;
    border-radius: 4px;
    height: 8px;
}

QProgressBar#BlinkTimerBar::chunk {
    background-color: #38BDF8;
    border-radius: 4px;
}

QProgressBar#BlinkTimerBar[overdue="true"]::chunk {
    background-color: #F59E0B;
}

QFrame#ReminderBanner {
    background-color: #422006;
    border: 1px solid #B45309;
    border-radius: 10px;
}

QLabel#ReminderText {
    font-size: 13px;
    font-weight: 600;
    color: #FEF3C7;
}

QPushButton#DismissButton {
    background-color: transparent;
    color: #FDE68A;
    border: 1px solid #B45309;
    border-radius: 6px;
    padding: 4px 10px;
    font-size: 12px;
    font-weight: 600;
}

QPushButton#DismissButton:hover {
    background-color: #78350F;
}

QPushButton#PrimaryButton {
    background-color: #38BDF8;
    color: #0F172A;
    border: none;
    border-radius: 8px;
    padding: 10px 22px;
    font-size: 13px;
    font-weight: 700;
}

QPushButton#PrimaryButton:hover {
    background-color: #7DD3FC;
}

QPushButton#PrimaryButton:disabled {
    background-color: #1E293B;
    color: #475569;
    border: 1px solid #334155;
}

QPushButton#SecondaryButton {
    background-color: #1E293B;
    color: #F8FAFC;
    border: 1px solid #475569;
    border-radius: 8px;
    padding: 10px 22px;
    font-size: 13px;
    font-weight: 600;
}

QPushButton#SecondaryButton:hover {
    background-color: #334155;
}

QPushButton#SecondaryButton:disabled {
    background-color: #0F172A;
    color: #475569;
    border: 1px solid #1E293B;
}
"""

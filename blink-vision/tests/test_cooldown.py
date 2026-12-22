from app.cooldown import Cooldown


def test_first_report_allowed_then_blocked_within_window():
    cd = Cooldown(seconds=120)
    assert cd.allow("benedikt", 100.0) is True
    assert cd.allow("benedikt", 150.0) is False


def test_allowed_again_after_window():
    cd = Cooldown(seconds=120)
    assert cd.allow("benedikt", 100.0) is True
    assert cd.allow("benedikt", 221.0) is True


def test_window_also_applies_backwards_for_a_backlog_processed_newest_first():
    cd = Cooldown(seconds=120)
    assert cd.allow("benedikt", 10_000.0) is True
    assert cd.allow("benedikt", 9_950.0) is False
    assert cd.allow("benedikt", 5_000.0) is True
    assert cd.allow("benedikt", 11_000.0) is True


def test_keys_are_independent():
    cd = Cooldown(seconds=120)
    assert cd.allow("benedikt", 100.0) is True
    assert cd.allow("partnerin", 100.0) is True

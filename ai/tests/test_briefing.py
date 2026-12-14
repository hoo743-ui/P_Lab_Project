"""LLM 브리핑 검사기(하네스) 테스트. GPU·모델 없이 돈다.
실제로 겪은 실수를 검사기가 잡는지, 맞는 문장을 막지 않는지, 실패 시 쓰는 템플릿이 자기 검사를 통과하는지 확인한다."""
import os
import sys

import pytest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "briefing"))

import run  # noqa: E402
from cases import random_results, synthetic_results  # noqa: E402
from test_checks import MUST_CATCH, MUST_PASS  # noqa: E402


@pytest.mark.parametrize("name,check,facts,text,expect", MUST_CATCH, ids=[c[0] for c in MUST_CATCH])
def test_checker_catches_mistakes(name, check, facts, text, expect):
    assert any(expect in p for p in check(text, facts))


@pytest.mark.parametrize("name,check,facts,text", MUST_PASS, ids=[c[0] for c in MUST_PASS])
def test_checker_passes_good_sentences(name, check, facts, text):
    assert check(text, facts) == []


def test_summary_orders_same_level_by_alarm_hours():
    items = run.s04_inputs([("4호기", {"level": "DANGER", "alarm_hours": 16.7}),
                            ("7호기", {"level": "DANGER", "alarm_hours": 22.4}),
                            ("1호기", {"level": "WARNING", "alarm_hours": 1.8})])[0]["items"]
    assert [r["equipment"] for r in items] == ["7호기", "4호기", "1호기"]


@pytest.mark.parametrize("results", list(synthetic_results()) + list(random_results(30, seed=0)))
def test_templates_pass_their_own_checks(results):
    for key, jobs in run.build_jobs(results).items():
        check, template = run.FNS[key]
        for f in jobs:
            assert check(template(f), f) == [], (key, f)


def test_hm_format():
    assert [run.hm(m) for m in (29, 60, 180, 73)] == ["29분", "1시간", "3시간", "1시간 13분"]

import { useEffect, useState, type ReactNode } from "react";
import { Link } from "react-router";
import { useInView } from "./useInView";
import logo from "./assets/logo.svg";
import check from "./assets/check-white.svg";
import apuGraph from "./assets/apu-graph.svg";
import shotReport from "./assets/shot-report.webp";
import shotUpload from "./assets/shot-upload.webp";
import shotResult from "./assets/shot-result.webp";
import shotJudge from "./assets/shot-judge.webp";
import shotRecord from "./assets/shot-record.webp";
import "./landing.css";

function Reveal({ children, delay = 0 }: { children: ReactNode; delay?: number }) {
  const [ref, pos] = useInView<HTMLDivElement>()
  return (
    <div ref={ref} className={`reveal ${pos}`} style={{ transitionDelay: pos === 'in' ? `${delay}ms` : '0ms' }}>
      {children}
    </div>
  )
}

function Brand() {
  return (
    <div className="brand">
      <img src={logo} width={26} height={26} alt="" />
      <span>설비 아침 리포트</span>
    </div>
  );
}

// Figma "랜딩/단계 항목"(116:28): 진행 중 = 배경+파란 원+진행 막대, 대기 = 흐리게+번호
function StepItem({
  title,
  desc,
  n,
  active,
  onClick,
}: {
  title: string;
  desc: string;
  n: number;
  active: boolean;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      className={`step ${active ? "active" : "wait"}`}
      onClick={onClick}
      aria-current={active}
    >
      <span className="step-no">
        {active ? <img src={check} width={18} height={18} alt="" /> : n}
      </span>
      <span className="step-body">
        <span className="step-title">{title}</span>
        <span className="step-desc">{desc}</span>
        {active && (
          <span className="bar">
            <i />
          </span>
        )}
      </span>
    </button>
  );
}

const STEPS = [
  {
    title: "업로드합니다",
    desc: "압축기마다 하루치 CSV를 올립니다. 잘못된 파일은 그 파일만 빠집니다.",
    img: shotUpload,
    shot: "파일 5개를 올리고 형식, 설비 연결, 센서 확인 결과를 보여 주는 분석하기 화면",
  },
  {
    title: "찾아냅니다",
    desc: "AI가 평소 범위를 벗어난 구간과 건강지수를 계산해 관리자에게 보냅니다.",
    img: shotResult,
    shot: "2단계 화면",
  },
  {
    title: "판정합니다",
    desc: "현장에서 설비를 한 대씩 보며 실제 이상인지 정상인지 고릅니다.",
    img: shotJudge,
    shot: "3단계 화면",
  },
  {
    title: "기록합니다",
    desc: "점검 지시를 받아 정비 내용을 쓰고, 관리자가 확정하면 이력으로 남습니다.",
    img: shotRecord,
    shot: "4단계 화면",
  },
];

export default function Landing() {
  const [active, setActive] = useState(0);
  const [paused, setPaused] = useState(false);
  useEffect(() => {
    if (paused || window.matchMedia("(prefers-reduced-motion: reduce)").matches)
      return;
    const t = setTimeout(() => setActive((v) => (v + 1) % STEPS.length), 3500);
    return () => clearTimeout(t);
  }, [active, paused]);

  return (
    <div className="lp">
      <div className="body">
        <section className="hero">
          <header className="hero-head">
            <Brand />
          </header>
          <div className="hero-grid">
            <Reveal>
              <div className="hero-copy">
                <h1>
                  어제 하루 기록으로
                  <br />
                  오늘 확인할 구간이
                  <br />
                  보입니다
                </h1>
                <p>
                  공장 설비의 하루치 센서 기록(1초 간격)을 올리면, AI가 이상
                  구간과 건강지수를 찾아 줍니다.
                </p>
                <Link to="/login" className="btn">
                  로그인하고 오늘 점검 시작하기
                </Link>
              </div>
            </Reveal>
            <Reveal delay={150}>
              <figure className="shot hero-shot">
                <img src={shotReport} alt="분석을 마친 대시보드의 센서 기록. 설비별 센서 7개의 하루 그래프와 이상 구간" />
              </figure>
            </Reveal>
          </div>
        </section>

        <section className="statement">
          <Reveal>
            <h2>
              <span className="line">
                공장 설비의
                <span className="chip">
                  <b>APU-05</b>
                  <img
                    src={apuGraph}
                    width={162}
                    height={44}
                    alt="APU-05 저장 탱크 압력 기록, 10:03부터 23:59까지 이상 구간"
                  />
                </span>
              </span>
              <span className="line">
                <em>이상점</em>을
              </span>
              <span className="line">아침에 먼저 찾아냅니다.</span>
            </h2>
          </Reveal>
          <Reveal delay={120}>
            <p>
              기계의 신호를 한 줄씩 비교합니다.
              <br />
              오늘 결과는 <Link to="/login">로그인해서 바로 확인</Link> 할 수
              있습니다.
            </p>
          </Reveal>
        </section>

        <section className="four">
          <div className="four-main">
            <Reveal>
              <h2>하루 한 번, 네 단계로 끝납니다</h2>
            </Reveal>
            <Reveal delay={120}>
              <div
                className="four-row"
                onMouseEnter={() => setPaused(true)}
                onMouseLeave={() => setPaused(false)}
              >
                <div className="step-list">
                  {STEPS.map((s, i) => (
                    <StepItem
                      key={s.title}
                      {...s}
                      n={i + 1}
                      active={i === active}
                      onClick={() => setActive(i)}
                    />
                  ))}
                </div>
                <figure key={active} className="shot step-shot">
                  <img src={STEPS[active].img} alt={STEPS[active].shot} />
                  <div className="fade" />
                </figure>
              </div>
            </Reveal>
          </div>
          <footer className="foot">
            <Brand />
            <span>P-Lab AI 실무 프로젝트</span>
          </footer>
        </section>
      </div>
    </div>
  );
}

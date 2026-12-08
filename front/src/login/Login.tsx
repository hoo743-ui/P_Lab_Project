import { useState } from "react";
import { useNavigate } from "react-router";
import logo from "../landing/assets/logo.svg";
import Button from "../components/Button";
import Card from "../components/Card";
import "./login.css";

const ROLES = ["현장 사용자", "관리자"];

// 로그인 API가 아직 없어서 입력값과 상관없이 대시보드로 넘어간다.
export default function Login() {
  const [role, setRole] = useState(ROLES[0]);
  const navigate = useNavigate();

  const submit = (e: React.FormEvent) => {
    e.preventDefault();
    sessionStorage.setItem("role", role);
    navigate("/dashboard");
  };

  return (
    <div className="login-page">
      <header className="login-head">
        <div className="brand">
          <img src={logo} width={26} height={26} alt="" />
          설비 아침 리포트
        </div>
        <Button variant="light" onClick={() => (navigate("/"))}>
          랜딩 페이지로 돌아가기
        </Button>
      </header>
      <main>
        <Card className="login-card">
          <form onSubmit={submit} noValidate>
            <h1>로그인</h1>
            <div className="roles" role="group" aria-label="역할 선택">
              {ROLES.map((r) => (
                <button
                  key={r}
                  type="button"
                  className={r === role ? "on" : ""}
                  aria-pressed={r === role}
                  onClick={() => setRole(r)}
                >
                  {r}
                </button>
              ))}
            </div>
            <label>
              이메일
              <input
                type="email"
                name="email"
                placeholder="name@example.com"
                autoComplete="email"
              />
            </label>
            <label>
              비밀번호
              <input
                type="password"
                name="password"
                autoComplete="current-password"
              />
            </label>
            <Button type="submit" className="submit">
              로그인
            </Button>
          </form>
        </Card>
      </main>
    </div>
  );
}

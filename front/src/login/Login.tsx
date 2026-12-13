import { useEffect, useState } from "react";
import { ApiError } from "../api/client";
import { login, me, type Role } from "../api/auth";
import { useNavigate } from "react-router";
import logo from "../landing/assets/logo.svg";
import Button from "../components/Button";
import Card from "../components/Card";
import "./login.css";

const ROLES: { label: string; value: Role }[] = [
  { label: "현장 사용자", value: "USER" },
  { label: "관리자", value: "ADMIN" },
];

export default function Login() {
  const [role, setRole] = useState<Role>("USER");
  const navigate = useNavigate();

  // 이미 로그인된 상태로 들어오면 대시보드로 보낸다. 비로그인(401)은 그대로 폼을 보여 준다.
  useEffect(() => {
    me().then(() => navigate("/dashboard", { replace: true }), () => {});
  }, [navigate]);

  const [error, setError] = useState("");

  const submit = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const form = new FormData(e.currentTarget);
    try {
      await login(String(form.get("email")), String(form.get("password")), role);
      navigate("/dashboard");
    } catch (err) {
      // 이미 로그인된 상태면 그대로 대시보드로 보낸다
      if (err instanceof ApiError && err.code === "user_already_authenticated") navigate("/dashboard");
      else setError(err instanceof ApiError ? err.message : "로그인에 실패했습니다");
    }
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
                  key={r.value}
                  type="button"
                  className={r.value === role ? "on" : ""}
                  aria-pressed={r.value === role}
                  onClick={() => setRole(r.value)}
                >
                  {r.label}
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
            {error && <p role="alert" style={{ color: "#d14343", margin: 0 }}>{error}</p>}
            <Button type="submit" className="submit">
              로그인
            </Button>
          </form>
        </Card>
      </main>
    </div>
  );
}

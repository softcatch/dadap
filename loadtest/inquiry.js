// 문의 접수 부하: 동시 사용자를 단계적으로 늘려 서버가 어디서 무너지는지 본다 (이슈 #1)
// 실행: k6 run loadtest/inquiry.js   (기본 http://localhost:3000, BASE=... 로 바꿈)
// 백엔드는 SPRING_PROFILES_ACTIVE=fake-ai 로 띄운다 — LLM 비용 없이 우리 서버·DB만 잰다
import http from 'k6/http';
import { check } from 'k6';

const BASE = __ENV.BASE || 'http://localhost:3000';

export const options = {
  scenarios: {
    ramp: {
      executor: 'ramping-vus',
      stages: [
        { duration: '1m', target: 5 },
        { duration: '1m', target: 10 },
        { duration: '1m', target: 20 },
        { duration: '1m', target: 40 },
        { duration: '30s', target: 0 },
      ],
    },
  },
  // 이슈 #1 완료 기준
  thresholds: {
    http_req_duration: ['p(95)<1000'],
    http_req_failed: ['rate<0.01'],
  },
};

// 로그인 세션 하나를 모든 가상 사용자가 같이 쓴다 (고객 계정이 시드 3개뿐)
export function setup() {
  const res = http.post(`${BASE}/api/login`, { username: 'customer1', password: __ENV.PASSWORD || 'pass1234' });
  check(res, { 'login 200': (r) => r.status === 200 });
  const products = http.get(`${BASE}/api/products`).json().map((p) => p.id);
  return { session: http.cookieJar().cookiesForURL(BASE).JSESSIONID[0], products };
}

export default function (data) {
  const productId = data.products[Math.floor(Math.random() * data.products.length)];
  const res = http.post(`${BASE}/api/inquiries`,
    JSON.stringify({ productId, content: `받은 지 사흘 됐는데 반품 되나요? (부하 ${__VU}-${__ITER})` }),
    { headers: { 'Content-Type': 'application/json', Cookie: `JSESSIONID=${data.session}` }, timeout: '60s' });
  check(res, { '201': (r) => r.status === 201 });
}

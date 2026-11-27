// jsdom에 없는 브라우저 API 중 antd가 쓰는 것만 채운다.
window.matchMedia ??= (query: string) => ({
  matches: false, media: query, onchange: null,
  addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {}, dispatchEvent: () => false,
})
globalThis.ResizeObserver ??= class { observe() {} unobserve() {} disconnect() {} }

// 실제 서버 호출 금지: 테스트가 따로 막지 않은 요청은 바로 실패시킨다.
globalThis.fetch = () => Promise.reject(new Error('테스트에서 네트워크 호출 금지'))

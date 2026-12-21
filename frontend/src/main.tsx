import { Amplify } from 'aws-amplify'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { setupTokenStorage } from './api/authApi'
import App from './App.tsx'
import './styles/index.css'

// 값은 저장소 최상위 .env에서 읽는다. 비어 있어도 화면 개발은 할 수 있다(로그인만 동작하지 않음).
const userPoolId = import.meta.env.VITE_COGNITO_USER_POOL_ID
const userPoolClientId = import.meta.env.VITE_COGNITO_CLIENT_ID

if (userPoolId && userPoolClientId) {
  Amplify.configure({ Auth: { Cognito: { userPoolId, userPoolClientId } } })
  setupTokenStorage()
} else {
  console.warn('Cognito 설정값(VITE_COGNITO_*)이 없어 로그인 기능 없이 실행합니다.')
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
)

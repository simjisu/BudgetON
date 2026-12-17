import { useState } from 'react'
import Icon from './icons'

/** 프로필 사진 동그라미. 사진이 없거나 불러오지 못하면 사람 아이콘을 보인다 */
export default function Avatar({ url, size = 34, iconSize = 18 }: { url: string | null; size?: number; iconSize?: number }) {
  const [failedUrl, setFailedUrl] = useState<string | null>(null)
  const showImage = url !== null && url !== failedUrl
  return (
    <span
      className="inline-flex flex-none items-center justify-center overflow-hidden rounded-full bg-sunk text-muted"
      style={{ width: size, height: size }}
    >
      {showImage ? (
        <img src={url} alt="" className="h-full w-full object-cover" onError={() => setFailedUrl(url)} />
      ) : (
        <Icon name="user" size={iconSize} />
      )}
    </span>
  )
}

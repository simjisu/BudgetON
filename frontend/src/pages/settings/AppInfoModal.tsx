import SettingsModal from './SettingsModal'

/** SET-106 앱 정보 */
export default function AppInfoModal({ onClose }: { onClose: () => void }) {
  return (
    <SettingsModal title="앱 정보" onClose={onClose}>
      <div className="text-[13px] text-muted">Budget:ON 체험판 · 버전 1.0</div>
    </SettingsModal>
  )
}

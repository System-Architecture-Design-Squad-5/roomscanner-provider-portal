import { useNavigate } from 'react-router-dom'
import Branch from '@/modules/branch/component/Branch'

export function BranchesPage() {
  const navigate = useNavigate()
  return <Branch onViewRooms={() => navigate('/rooms')} />
}

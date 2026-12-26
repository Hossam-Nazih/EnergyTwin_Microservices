import { useEffect, useState } from 'react';
import { api } from '../api/client';
import type { BuildingDto } from '../types';

// alerts only carry the building id, this turns it into the name
export function useBuildings(refreshKey?: unknown) {
  const [buildings, setBuildings] = useState<BuildingDto[]>([]);
  useEffect(() => {
    api.listBuildings().then(setBuildings).catch(() => {});
  }, [refreshKey]);
  const nameOf = (id: string) => {
    const b = buildings.find((x) => String(x.id) === id);
    return b ? b.name : `Building ${id}`;
  };
  return { buildings, nameOf };
}

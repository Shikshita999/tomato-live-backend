import React, { createContext, useContext, useState } from 'react';

export interface DeliveryArea {
  id: string;
  label: string;
  city: string;
  latitude: number;
  longitude: number;
}

export const DELIVERY_AREAS: DeliveryArea[] = [
  { id: 'indiranagar', label: 'Indiranagar, 100ft Rd', city: 'Bengaluru', latitude: 12.9716, longitude: 77.5946 },
  { id: 'koramangala', label: 'Koramangala 4th Block', city: 'Bengaluru', latitude: 12.9352, longitude: 77.6245 },
  { id: 'jayanagar', label: 'Jayanagar 3rd Block', city: 'Bengaluru', latitude: 12.9308, longitude: 77.5838 },
  { id: 'mgroad', label: 'MG Road & Church St', city: 'Bengaluru', latitude: 12.9765, longitude: 77.5993 },
];

interface LocationContextValue {
  area: DeliveryArea;
  setAreaById: (id: string) => void;
}

const STORAGE_KEY = 'tomato_live_area';
const LocationContext = createContext<LocationContextValue | undefined>(undefined);

export const LocationProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [area, setArea] = useState<DeliveryArea>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEY);
      if (saved) {
        const found = DELIVERY_AREAS.find((a) => a.id === saved);
        if (found) return found;
      }
    } catch {
      // ignore
    }
    return DELIVERY_AREAS[0];
  });

  const setAreaById = (id: string) => {
    const found = DELIVERY_AREAS.find((a) => a.id === id);
    if (found) {
      localStorage.setItem(STORAGE_KEY, found.id);
      setArea(found);
    }
  };

  return (
    <LocationContext.Provider value={{ area, setAreaById }}>
      {children}
    </LocationContext.Provider>
  );
};

export function useLocationArea() {
  const ctx = useContext(LocationContext);
  if (!ctx) throw new Error('useLocationArea must be used inside LocationProvider');
  return ctx;
}

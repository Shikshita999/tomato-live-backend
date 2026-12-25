import React, { createContext, useContext, useEffect, useState } from 'react';
import { MenuItem, Restaurant } from '../types';

export interface CartItem {
  item: MenuItem;
  quantity: number;
}

interface CartState {
  restaurant: Restaurant | null;
  items: CartItem[];
}

interface CartContextValue extends CartState {
  totalItems: number;
  subtotal: number;
  addItem: (restaurant: Restaurant, item: MenuItem) => { switchedRestaurant: boolean };
  updateQuantity: (itemId: string, delta: number) => void;
  clearCart: () => void;
}

const CART_KEY = 'tomato_live_cart';
const CartContext = createContext<CartContextValue | undefined>(undefined);

export const CartProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [cart, setCart] = useState<CartState>(() => {
    try {
      const saved = localStorage.getItem(CART_KEY);
      if (saved) return JSON.parse(saved);
    } catch {
      // ignore
    }
    return { restaurant: null, items: [] };
  });

  useEffect(() => {
    localStorage.setItem(CART_KEY, JSON.stringify(cart));
  }, [cart]);

  const addItem = (restaurant: Restaurant, item: MenuItem) => {
    let switchedRestaurant = false;
    setCart((prev) => {
      if (prev.restaurant && prev.restaurant.id !== restaurant.id && prev.items.length > 0) {
        switchedRestaurant = true;
        return { restaurant, items: [{ item, quantity: 1 }] };
      }
      const existing = prev.items.find((ci) => ci.item.id === item.id);
      if (existing) {
        return {
          restaurant,
          items: prev.items.map((ci) =>
            ci.item.id === item.id ? { ...ci, quantity: ci.quantity + 1 } : ci
          ),
        };
      }
      return {
        restaurant,
        items: [...prev.items, { item, quantity: 1 }],
      };
    });
    return { switchedRestaurant };
  };

  const updateQuantity = (itemId: string, delta: number) => {
    setCart((prev) => {
      const nextItems = prev.items
        .map((ci) => (ci.item.id === itemId ? { ...ci, quantity: ci.quantity + delta } : ci))
        .filter((ci) => ci.quantity > 0);
      return {
        restaurant: nextItems.length > 0 ? prev.restaurant : null,
        items: nextItems,
      };
    });
  };

  const clearCart = () => setCart({ restaurant: null, items: [] });

  const totalItems = cart.items.reduce((sum, ci) => sum + ci.quantity, 0);
  const subtotal = cart.items.reduce((sum, ci) => sum + ci.item.price * ci.quantity, 0);

  return (
    <CartContext.Provider
      value={{
        ...cart,
        totalItems,
        subtotal,
        addItem,
        updateQuantity,
        clearCart,
      }}
    >
      {children}
    </CartContext.Provider>
  );
};

export function useCart() {
  const ctx = useContext(CartContext);
  if (!ctx) throw new Error('useCart must be used inside CartProvider');
  return ctx;
}

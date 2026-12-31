import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { ApiError, api, setActiveUserId } from '../api/client';
import type { UserResponse } from '../api/types';
import {
  clearSelectedUserId,
  loadSelectedUserId,
  saveSelectedUserId,
} from '../utils/userStorage';

interface UserContextValue {
  users: UserResponse[];
  currentUser: UserResponse | null;
  loading: boolean;
  isSwitchingRoute: boolean;
  error: ApiError | Error | null;
  selectUser: (userId: number) => void;
  createUser: (
    name: string,
    options?: { selectAfterCreate?: boolean },
  ) => Promise<UserResponse>;
  renameUser: (userId: number, name: string) => Promise<UserResponse>;
  refreshUsers: () => Promise<void>;
}

function getCleanPathForUserSwitch(pathname: string, search: string): string | null {
  if (pathname.startsWith('/session/')) {
    return '/';
  }
  if (pathname === '/history' && search) {
    const params = new URLSearchParams(search);
    if (params.has('exerciseId') || params.has('fromSession')) {
      params.delete('exerciseId');
      params.delete('fromSession');
      const nextSearch = params.toString();
      return nextSearch ? `/history?${nextSearch}` : '/history';
    }
  }
  return null;
}

const UserContext = createContext<UserContextValue | null>(null);

export function UserProvider({ children }: { children: ReactNode }) {
  const navigate = useNavigate();
  const location = useLocation();

  const [users, setUsers] = useState<UserResponse[]>([]);
  const [currentUserId, setCurrentUserId] = useState<number | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<ApiError | Error | null>(null);
  const [pendingCleanUrl, setPendingCleanUrl] = useState<string | null>(null);

  const currentUserIdRef = useRef<number | null>(null);
  const loadSeqRef = useRef(0);
  const locationRef = useRef(location);
  locationRef.current = location;

  const currentFullPath = `${location.pathname}${location.search}`;
  const isSwitchingRoute =
    pendingCleanUrl !== null && currentFullPath !== pendingCleanUrl;

  useEffect(() => {
    if (pendingCleanUrl !== null && currentFullPath === pendingCleanUrl) {
      setPendingCleanUrl(null);
    }
  }, [pendingCleanUrl, currentFullPath]);

  const cleanupRouteForUserSwitch = useCallback(() => {
    const loc = locationRef.current;
    const target = getCleanPathForUserSwitch(loc.pathname, loc.search);
    if (target !== null) {
      setPendingCleanUrl(target);
      navigate(target, { replace: true });
    }
  }, [navigate]);

  const applySelectedUser = useCallback((userId: number | null) => {
    setActiveUserId(userId);
    currentUserIdRef.current = userId;
    if (userId === null) {
      clearSelectedUserId();
    } else {
      saveSelectedUserId(userId);
    }
    setCurrentUserId(userId);
  }, []);

  const refreshUsers = useCallback(async () => {
    const reqId = ++loadSeqRef.current;
    setLoading(true);
    setError(null);

    try {
      const fetched = await api.listUsers();
      if (reqId !== loadSeqRef.current) {
        return;
      }

      if (fetched.length === 0) {
        applySelectedUser(null);
        setUsers([]);
        return;
      }

      const candidateId = currentUserIdRef.current ?? loadSelectedUserId();
      const matched =
        candidateId !== null && fetched.some((u) => u.id === candidateId);
      const resolvedId = matched ? candidateId : fetched[0].id;

      // Update client X-User-Id synchronously before rendering user-scoped routes
      applySelectedUser(resolvedId);
      setUsers(fetched);
      if (candidateId !== null && !matched) {
        cleanupRouteForUserSwitch();
      }
    } catch (err: unknown) {
      if (reqId !== loadSeqRef.current) {
        return;
      }
      setError(
        err instanceof Error ? err : new Error('Failed to load user profiles.'),
      );
    } finally {
      if (reqId === loadSeqRef.current) {
        setLoading(false);
      }
    }
  }, [applySelectedUser, cleanupRouteForUserSwitch]);

  useEffect(() => {
    void refreshUsers();
  }, [refreshUsers]);

  const selectUser = useCallback(
    (userId: number) => {
      if (userId === currentUserIdRef.current) {
        return;
      }
      if (!users.some((u) => u.id === userId)) {
        return;
      }
      applySelectedUser(userId);
      cleanupRouteForUserSwitch();
    },
    [users, applySelectedUser, cleanupRouteForUserSwitch],
  );

  const createUser = useCallback(
    async (
      name: string,
      options?: { selectAfterCreate?: boolean },
    ): Promise<UserResponse> => {
      const created = await api.createUser({ name });
      setUsers((prev) =>
        [...prev, created].sort((a, b) => a.id - b.id),
      );

      const shouldSelect =
        options?.selectAfterCreate === true ||
        currentUserIdRef.current === null;
      if (shouldSelect) {
        applySelectedUser(created.id);
        cleanupRouteForUserSwitch();
      }

      return created;
    },
    [applySelectedUser, cleanupRouteForUserSwitch],
  );

  const renameUser = useCallback(
    async (userId: number, name: string): Promise<UserResponse> => {
      const updated = await api.updateUser(userId, { name });
      setUsers((prev) =>
        prev.map((u) => (u.id === updated.id ? updated : u)),
      );
      return updated;
    },
    [],
  );

  const currentUser = useMemo(
    () => users.find((u) => u.id === currentUserId) ?? null,
    [users, currentUserId],
  );

  const value = useMemo<UserContextValue>(
    () => ({
      users,
      currentUser,
      loading,
      isSwitchingRoute,
      error,
      selectUser,
      createUser,
      renameUser,
      refreshUsers,
    }),
    [
      users,
      currentUser,
      loading,
      isSwitchingRoute,
      error,
      selectUser,
      createUser,
      renameUser,
      refreshUsers,
    ],
  );

  return <UserContext.Provider value={value}>{children}</UserContext.Provider>;
}

export function useUser(): UserContextValue {
  const ctx = useContext(UserContext);
  if (!ctx) {
    throw new Error('useUser must be used within a UserProvider');
  }
  return ctx;
}

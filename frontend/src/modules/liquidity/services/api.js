import axios from 'axios';
import { apiUrl } from '@/lib/apiConfig';
import { getAuthToken } from '@/services/finviewApi';

const api = axios.create({
  baseURL: apiUrl('/api'),
  headers: {
    'Content-Type': 'application/json',
  },
});

export const setAuthTokenGetter = () => {
  // Handled centrally by FinView JWT session store
};

api.interceptors.request.use(
  async (config) => {
    const token = getAuthToken();
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

export default api;

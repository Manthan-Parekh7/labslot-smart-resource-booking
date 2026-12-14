import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { Eye, EyeOff, Loader2 } from 'lucide-react';
import { Alert } from '@/components/ui/Alert';
import { Button } from '@/components/ui/Button';
import { Input, Label } from '@/components/ui/Input';
import { getDashboardPathForRole } from '@/context/authState';
import { AuthLayout } from '@/features/auth/components/AuthLayout';
import { useAuth } from '@/hooks/useAuth';
import { getUtf8ByteLength } from '@/lib/jwt';
import { extractApiError } from '@/services/apiClient';

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const registeredEmail = location.state?.registeredEmail || '';
  const registrationSuccess = Boolean(location.state?.registrationSuccess);

  const [email, setEmail] = useState(registeredEmail);
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);

  const validate = () => {
    const errors = {};
    const trimmedEmail = email.trim();

    if (!trimmedEmail) {
      errors.email = 'Email is required';
    } else if (!EMAIL_REGEX.test(trimmedEmail)) {
      errors.email = 'Enter a valid university email address';
    } else if (trimmedEmail.length > 255) {
      errors.email = 'Email must not exceed 255 characters';
    }

    if (!password) {
      errors.password = 'Password is required';
    } else if (getUtf8ByteLength(password) > 72) {
      errors.password = 'Password must not exceed 72 UTF-8 bytes';
    }

    return errors;
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (isSubmitting) {
      return;
    }

    const errors = validate();
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      setFormError('');
      return;
    }

    setIsSubmitting(true);
    setFieldErrors({});
    setFormError('');

    try {
      const user = await login({ email: email.trim(), password });
      const requestedFrom = location.state?.from?.pathname;
      const targetPath =
        requestedFrom && requestedFrom !== '/login' && requestedFrom !== '/register'
          ? requestedFrom
          : getDashboardPathForRole(user.role);
      navigate(targetPath, { replace: true });
    } catch (error) {
      const apiError = extractApiError(error);
      if (Object.keys(apiError.fieldErrors).length > 0) {
        setFieldErrors(apiError.fieldErrors);
      }
      setFormError(apiError.message);
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <AuthLayout
      title="Sign in to LabSlot"
      subtitle="Access university laboratories, equipment, and reservations"
    >
      <form onSubmit={handleSubmit} noValidate className="space-y-5">
        {registrationSuccess && (
          <Alert variant="success" title="Student account created">
            Sign in with your university email and password to continue.
          </Alert>
        )}

        {formError && <Alert variant="error">{formError}</Alert>}

        <div>
          <Label htmlFor="login-email">Email address</Label>
          <Input
            id="login-email"
            name="email"
            type="email"
            autoComplete="email"
            placeholder="name@university.edu"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            hasError={Boolean(fieldErrors.email)}
            disabled={isSubmitting}
            className="mt-1.5"
          />
          {fieldErrors.email && (
            <p className="mt-1.5 text-xs text-red-600">{fieldErrors.email}</p>
          )}
        </div>

        <div>
          <Label htmlFor="login-password">Password</Label>
          <div className="relative mt-1.5">
            <Input
              id="login-password"
              name="password"
              type={showPassword ? 'text' : 'password'}
              autoComplete="current-password"
              placeholder="Enter your password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              hasError={Boolean(fieldErrors.password)}
              disabled={isSubmitting}
              className="pr-10"
            />
            <button
              type="button"
              onClick={() => setShowPassword((prev) => !prev)}
              className="absolute inset-y-0 right-0 flex items-center px-3 text-slate-400 hover:text-slate-600"
              aria-label={showPassword ? 'Hide password' : 'Show password'}
            >
              {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
            </button>
          </div>
          {fieldErrors.password && (
            <p className="mt-1.5 text-xs text-red-600">{fieldErrors.password}</p>
          )}
        </div>

        <Button type="submit" disabled={isSubmitting} className="w-full">
          {isSubmitting ? (
            <>
              <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
              Signing in...
            </>
          ) : (
            'Sign in'
          )}
        </Button>

        <p className="text-center text-sm text-slate-600">
          New student?{' '}
          <Link
            to="/register"
            className="font-medium text-indigo-600 hover:text-indigo-700"
          >
            Create a student account
          </Link>
        </p>
      </form>
    </AuthLayout>
  );
}

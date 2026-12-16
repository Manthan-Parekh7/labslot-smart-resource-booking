import { useEffect, useState } from 'react';
import { Boxes, Loader2, X } from 'lucide-react';
import { Alert } from '@/components/ui/Alert';
import { Button } from '@/components/ui/Button';
import { Input, Label } from '@/components/ui/Input';

const CATEGORY_OPTIONS = ['LAB', 'PROJECTOR', 'LAPTOP', 'CAMERA', 'OTHER'];
const MAX_NAME_LENGTH = 150;

export function ResourceFormDialog({
  isOpen,
  mode,
  initialResource,
  isSubmitting,
  errorState,
  onSubmit,
  onClose,
}) {
  const [name, setName] = useState('');
  const [category, setCategory] = useState('LAB');
  const [description, setDescription] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  useEffect(() => {
    if (!isOpen) {
      return;
    }
    if (mode === 'edit' && initialResource) {
      setName(initialResource.name || '');
      setCategory(initialResource.category || 'LAB');
      setDescription(initialResource.description || '');
    } else {
      setName('');
      setCategory('LAB');
      setDescription('');
    }
    setFieldErrors({});
  }, [isOpen, mode, initialResource]);

  useEffect(() => {
    if (!isOpen) {
      return undefined;
    }
    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !isSubmitting) {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [isOpen, isSubmitting, onClose]);

  if (!isOpen) {
    return null;
  }

  const mergedFieldErrors = {
    ...(errorState?.fieldErrors || {}),
    ...fieldErrors,
  };

  const validate = () => {
    const errors = {};
    const trimmedName = name.trim();
    if (!trimmedName) {
      errors.name = 'Resource name is required.';
    } else if (trimmedName.length > MAX_NAME_LENGTH) {
      errors.name = `Resource name must not exceed ${MAX_NAME_LENGTH} characters.`;
    }
    if (!CATEGORY_OPTIONS.includes(category)) {
      errors.category = 'Please select a valid resource category.';
    }
    return errors;
  };

  const handleSubmit = (event) => {
    event.preventDefault();
    if (isSubmitting) {
      return;
    }
    const errors = validate();
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      return;
    }
    const trimmedDescription = description.trim();
    onSubmit({
      name: name.trim(),
      category,
      description: trimmedDescription.length > 0 ? trimmedDescription : null,
    });
  };

  const isEdit = mode === 'edit';

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="resource-form-title"
    >
      <div className="w-full max-w-lg rounded-xl border border-slate-200 bg-white shadow-xl">
        <div className="flex items-start justify-between border-b border-slate-100 px-6 py-4">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600">
              <Boxes className="h-5 w-5" aria-hidden="true" />
            </div>
            <div>
              <h2 id="resource-form-title" className="text-base font-semibold text-slate-900">
                {isEdit ? `Edit Resource #${initialResource?.id}` : 'Create Resource'}
              </h2>
              <p className="text-xs text-slate-500">
                {isEdit
                  ? 'Update resource metadata. Operational status is managed separately.'
                  : 'New resources are created with ACTIVE status.'}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={isSubmitting}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600 disabled:cursor-not-allowed disabled:opacity-50"
            aria-label="Close resource form"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} noValidate>
          <div className="space-y-4 px-6 py-5">
            {errorState?.message && (
              <Alert variant="error" title="Save failed">
                {errorState.message}
              </Alert>
            )}

            <div>
              <Label htmlFor="resource-name">Resource name</Label>
              <Input
                id="resource-name"
                type="text"
                maxLength={MAX_NAME_LENGTH}
                placeholder="e.g. Electron Microscopy Suite"
                value={name}
                onChange={(e) => {
                  setName(e.target.value);
                  setFieldErrors((prev) => ({ ...prev, name: undefined }));
                }}
                hasError={Boolean(mergedFieldErrors.name)}
                disabled={isSubmitting}
                className="mt-1.5"
              />
              {mergedFieldErrors.name && (
                <p className="mt-1.5 text-xs text-red-600">{mergedFieldErrors.name}</p>
              )}
            </div>

            <div>
              <Label htmlFor="resource-category">Category</Label>
              <select
                id="resource-category"
                value={category}
                onChange={(e) => {
                  setCategory(e.target.value);
                  setFieldErrors((prev) => ({ ...prev, category: undefined }));
                }}
                disabled={isSubmitting}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none disabled:cursor-not-allowed disabled:bg-slate-50"
              >
                {CATEGORY_OPTIONS.map((opt) => (
                  <option key={opt} value={opt}>
                    {opt}
                  </option>
                ))}
              </select>
              {mergedFieldErrors.category && (
                <p className="mt-1.5 text-xs text-red-600">{mergedFieldErrors.category}</p>
              )}
            </div>

            <div>
              <Label htmlFor="resource-description">Description (optional)</Label>
              <textarea
                id="resource-description"
                rows={3}
                placeholder="Location, equipment specs, or usage notes..."
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                disabled={isSubmitting}
                className="mt-1.5 block w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none disabled:cursor-not-allowed disabled:bg-slate-50"
              />
            </div>
          </div>

          <div className="flex items-center justify-end gap-3 border-t border-slate-100 px-6 py-4">
            <Button variant="secondary" onClick={onClose} disabled={isSubmitting}>
              Cancel
            </Button>
            <Button type="submit" disabled={isSubmitting}>
              {isSubmitting ? (
                <>
                  <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                  {isEdit ? 'Saving changes...' : 'Creating resource...'}
                </>
              ) : isEdit ? (
                'Save Changes'
              ) : (
                'Create Resource'
              )}
            </Button>
          </div>
        </form>
      </div>
    </div>
  );
}

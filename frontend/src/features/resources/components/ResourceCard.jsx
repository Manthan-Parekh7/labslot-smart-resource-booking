import { Link } from 'react-router-dom';
import {
  ArrowRight,
  Camera,
  FlaskConical,
  Laptop,
  Package,
  Projector,
} from 'lucide-react';
import { Badge } from '@/components/ui/Badge';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { ResourceStatusBadge } from '@/features/resources/components/ResourceStatusBadge';

const CATEGORY_ICONS = {
  LAB: FlaskConical,
  PROJECTOR: Projector,
  LAPTOP: Laptop,
  CAMERA: Camera,
  OTHER: Package,
};

export function ResourceCard({ resource }) {
  const CategoryIcon = CATEGORY_ICONS[resource.category] || Package;

  return (
    <Card className="flex h-full flex-col justify-between transition-all hover:border-indigo-200 hover:shadow-sm">
      <CardHeader className="space-y-3 border-b-0 pb-3">
        <div className="flex items-start justify-between gap-2">
          <Badge className="gap-1.5 bg-slate-100 text-slate-700 border-slate-200">
            <CategoryIcon className="h-3.5 w-3.5 text-slate-500" aria-hidden="true" />
            <span>{resource.category}</span>
          </Badge>
          <ResourceStatusBadge status={resource.status} />
        </div>
        <div>
          <CardTitle className="text-base leading-snug text-slate-900">
            {resource.name}
          </CardTitle>
          <CardDescription className="mt-1.5 line-clamp-2 text-sm text-slate-600">
            {resource.description || 'No description provided.'}
          </CardDescription>
        </div>
      </CardHeader>

      <CardContent className="border-t border-slate-100 pt-3.5 pb-4">
        <Link
          to={`/resources/${resource.id}`}
          className="inline-flex items-center gap-1.5 text-sm font-medium text-indigo-600 transition-colors hover:text-indigo-700 focus-visible:outline-none focus-visible:underline"
        >
          <span>View Details</span>
          <ArrowRight className="h-4 w-4" aria-hidden="true" />
        </Link>
      </CardContent>
    </Card>
  );
}

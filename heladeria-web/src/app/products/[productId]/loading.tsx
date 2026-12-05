import { PageContainer } from "@/components/shared/PageContainer";
import { Skeleton } from "@/components/ui/skeleton";

export default function ProductLoading() {
  return (
    <PageContainer className="py-10">
      <div className="grid gap-10 md:grid-cols-2">
        <Skeleton className="aspect-[3/2] w-full rounded-3xl" />
        <div className="space-y-4">
          <Skeleton className="h-10 w-3/4" />
          <Skeleton className="h-6 w-32" />
          <Skeleton className="h-24 w-full" />
          <Skeleton className="h-12 w-48 rounded-full" />
        </div>
      </div>
    </PageContainer>
  );
}
